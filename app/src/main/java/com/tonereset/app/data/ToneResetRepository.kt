package com.tonereset.app.data

import android.content.Context
import com.tonereset.app.model.SessionRecord
import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.SymptomEntry
import com.tonereset.app.model.SyncPrivacyState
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

    private val _syncPrivacy = MutableStateFlow(loadSyncPrivacy())
    val syncPrivacy: StateFlow<SyncPrivacyState> = _syncPrivacy.asStateFlow()

    fun updateSyncPrivacy(transform: (SyncPrivacyState) -> SyncPrivacyState) {
        val updated = transform(_syncPrivacy.value)
        _syncPrivacy.value = updated
        saveSyncPrivacy(updated)
    }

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

    fun exportCanonicalVaultJson(): String {
        val s = _settings.value
        val settingsObj = JSONObject().apply {
            put("leftTinnitusFreqHz", s.leftTinnitusFreqHz.toDouble())
            put("rightTinnitusFreqHz", s.rightTinnitusFreqHz.toDouble())
            put("linkEarPitch", s.linkEarPitch)
            put("mode", if (s.mode == TherapyMode.NOTCHED_NOISE) "notched" else "cr")
            put("spacingModel", if (s.spacingModel == SpacingModel.ERB_TASS_2019) "erb" else "classic")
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
                        put("leftDb", g.leftDb.toDouble())
                        put("rightDb", g.rightDb.toDouble())
                    })
                }
            })
        }
        val sessionsArr = JSONArray().apply {
            _sessions.value.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("timestampMs", r.timestampMs)
                    put("mode", if (r.mode == TherapyMode.NOTCHED_NOISE) "notched" else "cr")
                    put("durationSeconds", r.durationSeconds)
                    put("leftFreqHz", r.leftFreqHz.toDouble())
                    put("rightFreqHz", r.rightFreqHz.toDouble())
                })
            }
        }
        val symptomsArr = JSONArray().apply {
            _symptoms.value.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("timestampMs", e.timestampMs)
                    put("loudness", e.loudness)
                    put("annoyance", e.annoyance)
                    put("note", e.note)
                    if (e.matchedSlDb != null) put("matchedSlDb", e.matchedSlDb)
                    if (e.matchedSlFreqHz != null) put("matchedSlFreqHz", e.matchedSlFreqHz.toDouble())
                })
            }
        }
        return JSONObject().apply {
            put("settings", settingsObj)
            put("sessions", sessionsArr)
            put("symptoms", symptomsArr)
        }.toString()
    }

    fun importCanonicalVaultJson(rawJson: String) {
        val root = JSONObject(rawJson)
        root.optJSONObject("settings")?.let { obj ->
            val gainsArr = obj.optJSONArray("toneGains")
            val gains = (0 until 4).map { idx ->
                val gObj = gainsArr?.optJSONObject(idx)
                ToneGainDb(
                    leftDb = (gObj?.optDouble("leftDb", gObj.optDouble("l", 0.0)) ?: 0.0).toFloat(),
                    rightDb = (gObj?.optDouble("rightDb", gObj.optDouble("r", 0.0)) ?: 0.0).toFloat()
                )
            }
            val modeStr = obj.optString("mode", "cr")
            val mode = if (modeStr == "notched" || modeStr == TherapyMode.NOTCHED_NOISE.name) {
                TherapyMode.NOTCHED_NOISE
            } else {
                TherapyMode.ACOUSTIC_CR
            }
            val spacingStr = obj.optString("spacingModel", "classic")
            val spacing = if (spacingStr == "erb" || spacingStr == SpacingModel.ERB_TASS_2019.name) {
                SpacingModel.ERB_TASS_2019
            } else {
                SpacingModel.CLASSIC_TASS_2012
            }
            val importedSettings = TherapySettings(
                leftTinnitusFreqHz = obj.optDouble("leftTinnitusFreqHz", 6000.0).toFloat(),
                rightTinnitusFreqHz = obj.optDouble("rightTinnitusFreqHz", 6000.0).toFloat(),
                linkEarPitch = obj.optBoolean("linkEarPitch", false),
                mode = mode,
                spacingModel = spacing,
                cycleRateHz = obj.optDouble("cycleRateHz", 1.5).toFloat(),
                onCycles = obj.optInt("onCycles", 3),
                offCycles = obj.optInt("offCycles", 2),
                notchWidthOctaves = obj.optDouble("notchWidthOctaves", 0.5).toFloat(),
                masterVolume = obj.optDouble("masterVolume", 0.35).toFloat(),
                toneGains = gains,
                linkEarGains = obj.optBoolean("linkEarGains", false),
                noiseBalanceLeftDb = obj.optDouble("noiseBalanceLeftDb", 0.0).toFloat(),
                noiseBalanceRightDb = obj.optDouble("noiseBalanceRightDb", 0.0).toFloat(),
                sessionMinutes = obj.optInt("sessionMinutes", 60)
            ).sanitized()
            _settings.value = importedSettings
            saveSettings(importedSettings)
        }
        root.optJSONArray("sessions")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val m = o.optString("mode", "cr")
                SessionRecord(
                    id = o.getLong("id"),
                    timestampMs = o.getLong("timestampMs"),
                    mode = if (m == "notched" || m == TherapyMode.NOTCHED_NOISE.name) {
                        TherapyMode.NOTCHED_NOISE
                    } else {
                        TherapyMode.ACOUSTIC_CR
                    },
                    durationSeconds = o.getLong("durationSeconds"),
                    leftFreqHz = o.optDouble("leftFreqHz", 6000.0).toFloat(),
                    rightFreqHz = o.optDouble("rightFreqHz", 6000.0).toFloat()
                )
            }
            _sessions.value = list
            saveSessions(list)
        }
        root.optJSONArray("symptoms")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SymptomEntry(
                    id = o.getLong("id"),
                    timestampMs = o.getLong("timestampMs"),
                    loudness = o.getInt("loudness"),
                    annoyance = o.getInt("annoyance"),
                    note = o.optString("note", ""),
                    matchedSlDb = if (o.has("matchedSlDb") && !o.isNull("matchedSlDb")) o.getInt("matchedSlDb") else null,
                    matchedSlFreqHz = if (o.has("matchedSlFreqHz") && !o.isNull("matchedSlFreqHz")) o.getDouble("matchedSlFreqHz").toFloat() else null
                )
            }
            _symptoms.value = list
            saveSymptoms(list)
        }
    }

    fun exportCsv(): String {
        val sb = StringBuilder("type,timestamp_ms,mode,duration_sec,left_hz,right_hz,loudness_1_10,annoyance_1_10,matched_sl_db,note\n")
        _symptoms.value.forEach { e ->
            val safeNote = "\"" + e.note.replace("\"", "\"\"") + "\""
            sb.append("checkin,${e.timestampMs},,,,,${e.loudness},${e.annoyance},${e.matchedSlDb ?: ""},$safeNote\n")
        }
        _sessions.value.forEach { r ->
            val modeStr = if (r.mode == TherapyMode.NOTCHED_NOISE) "notched" else "cr"
            sb.append("session,${r.timestampMs},$modeStr,${r.durationSeconds},${r.leftFreqHz},${r.rightFreqHz},,,,\n")
        }
        return sb.toString()
    }

    private fun saveSyncPrivacy(state: SyncPrivacyState) {
        val obj = JSONObject().apply {
            put("syncCode", state.syncCode ?: JSONObject.NULL)
            put("lastSyncDay", state.lastSyncDay ?: JSONObject.NULL)
            put("studyOptIn", state.studyOptIn)
            put("studyId", state.studyId ?: JSONObject.NULL)
            put("studyDeleteToken", state.studyDeleteToken ?: JSONObject.NULL)
            put("studyBaselineMs", state.studyBaselineMs ?: JSONObject.NULL)
        }
        prefs.edit().putString(KEY_SYNC_PRIVACY, obj.toString()).apply()
    }

    private fun loadSyncPrivacy(): SyncPrivacyState {
        val raw = prefs.getString(KEY_SYNC_PRIVACY, null) ?: return SyncPrivacyState()
        return runCatching {
            val o = JSONObject(raw)
            SyncPrivacyState(
                syncCode = if (o.isNull("syncCode")) null else o.optString("syncCode"),
                lastSyncDay = if (o.isNull("lastSyncDay")) null else o.optString("lastSyncDay"),
                studyOptIn = o.optBoolean("studyOptIn", false),
                studyId = if (o.isNull("studyId")) null else o.optString("studyId"),
                studyDeleteToken = if (o.isNull("studyDeleteToken")) null else o.optString("studyDeleteToken"),
                studyBaselineMs = if (o.isNull("studyBaselineMs")) null else o.optLong("studyBaselineMs")
            )
        }.getOrDefault(SyncPrivacyState())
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
        private const val KEY_SYNC_PRIVACY = "sync_privacy_json"

        @Volatile
        private var instance: ToneResetRepository? = null

        fun getInstance(context: Context): ToneResetRepository {
            return instance ?: synchronized(this) {
                instance ?: ToneResetRepository(context).also { instance = it }
            }
        }
    }
}
