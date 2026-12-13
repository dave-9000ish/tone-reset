package com.tonereset.app.data

import com.tonereset.app.model.CommunityStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RemoteVault(
    val ivB64: String,
    val ciphertextB64: String,
    val updatedDay: String
)

object SyncApiClient {
    private const val BASE_URL = "https://tonereset.9000ish.uk"

    suspend fun putVault(
        vaultId: String,
        authToken: String,
        blob: EncryptedVaultBlob
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("iv_b64", blob.ivB64)
                put("ciphertext_b64", blob.ciphertextB64)
            }.toString()
            val (code, resp) = request("PUT", "/api/vault/$vaultId", authToken, body)
            val json = JSONObject(resp)
            if (code !in 200..299) {
                error(json.optString("error", "HTTP $code"))
            }
            json.optString("updated_day", "")
        }
    }

    suspend fun getVault(
        vaultId: String,
        authToken: String
    ): Result<RemoteVault> = withContext(Dispatchers.IO) {
        runCatching {
            val (code, resp) = request("GET", "/api/vault/$vaultId", authToken, null)
            val json = JSONObject(resp)
            if (code !in 200..299) {
                error(json.optString("error", "HTTP $code"))
            }
            RemoteVault(
                ivB64 = json.getString("iv_b64"),
                ciphertextB64 = json.getString("ciphertext_b64"),
                updatedDay = json.optString("updated_day", "")
            )
        }
    }

    suspend fun deleteVault(
        vaultId: String,
        authToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (code, resp) = request("DELETE", "/api/vault/$vaultId", authToken, null)
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(resp).optString("error") }.getOrDefault("HTTP $code")
                error(msg)
            }
        }
    }

    suspend fun postStudyCheckin(
        deleteToken: String,
        payloadJson: JSONObject
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (code, resp) = request("POST", "/api/study/checkin", deleteToken, payloadJson.toString())
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(resp).optString("error") }.getOrDefault("HTTP $code")
                error(msg)
            }
        }
    }

    suspend fun deleteStudyParticipant(
        studyId: String,
        deleteToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (code, resp) = request("DELETE", "/api/study/$studyId", deleteToken, null)
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(resp).optString("error") }.getOrDefault("HTTP $code")
                error(msg)
            }
        }
    }

    suspend fun fetchCommunityStats(): Result<CommunityStats> = withContext(Dispatchers.IO) {
        runCatching {
            val (code, resp) = request("GET", "/api/stats", null, null)
            val json = JSONObject(resp)
            if (code !in 200..299) {
                error(json.optString("error", "HTTP $code"))
            }
            CommunityStats(
                ready = json.optBoolean("ready", false),
                participantCount = json.optInt("participantCount", 0),
                totalCheckins = json.optInt("totalCheckins", 0),
                minRequired = json.optInt("minRequired", 10),
                baselineLoudness = json.optDouble("baselineLoudness", 0.0),
                latestLoudness = json.optDouble("latestLoudness", 0.0),
                baselineAnnoyance = json.optDouble("baselineAnnoyance", 0.0),
                latestAnnoyance = json.optDouble("latestAnnoyance", 0.0)
            )
        }
    }

    private fun request(
        method: String,
        path: String,
        bearerToken: String?,
        body: String?
    ): Pair<Int, String> {
        val conn = (URL("$BASE_URL$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 10_000
            useCaches = false
            setRequestProperty("Accept", "application/json")
            if (bearerToken != null) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: "{}"
            code to text
        } finally {
            conn.disconnect()
        }
    }
}
