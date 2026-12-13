package com.tonereset.app.data

import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.TherapyMode
import com.tonereset.app.model.TherapySettings
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max
import kotlin.math.roundToInt

data class VaultKeys(
    val vaultId: String,
    val authToken: String,
    val aesKeyBytes: ByteArray
)

data class EncryptedVaultBlob(
    val ivB64: String,
    val ciphertextB64: String
)

object CryptoSync {
    private const val CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val SALT_BYTES = "tonereset-hkdf-salt-2026".toByteArray(StandardCharsets.UTF_8)
    private val secureRandom = SecureRandom()

    fun generateSyncCode(): String {
        val bytes = ByteArray(20)
        secureRandom.nextBytes(bytes)
        val sb = StringBuilder(40)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(CROCKFORD[v and 31])
            sb.append(CROCKFORD[(v shr 3) and 31])
        }
        val code = sb.substring(0, 32)
        return "TR-" + code.chunked(4).joinToString("-")
    }

    fun normalizeSyncCode(raw: String): String {
        val cleaned = raw.uppercase().replace(Regex("[^A-Z0-9]"), "")
        require(cleaned.length >= 24) { "Sync code is too short." }
        return cleaned
    }

    fun deriveVaultKeys(syncCode: String): VaultKeys {
        val normalized = normalizeSyncCode(syncCode)
        val ikm = normalized.toByteArray(StandardCharsets.UTF_8)
        val prk = hmacSha256(SALT_BYTES, ikm)

        val vaultId = toHex(hkdfExpand32(prk, "tonereset-vault-id-v1"))
        val authToken = toHex(hkdfExpand32(prk, "tonereset-vault-auth-v1"))
        val aesKeyBytes = hkdfExpand32(prk, "tonereset-vault-aes-gcm-v1")
        return VaultKeys(vaultId = vaultId, authToken = authToken, aesKeyBytes = aesKeyBytes)
    }

    fun encryptVaultPayload(aesKeyBytes: ByteArray, plaintextJson: String): EncryptedVaultBlob {
        val iv = ByteArray(12)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(aesKeyBytes, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plaintextJson.toByteArray(StandardCharsets.UTF_8))
        val enc = Base64.getEncoder()
        return EncryptedVaultBlob(
            ivB64 = enc.encodeToString(iv),
            ciphertextB64 = enc.encodeToString(encrypted)
        )
    }

    fun decryptVaultPayload(aesKeyBytes: ByteArray, ivB64: String, ciphertextB64: String): String {
        val dec = Base64.getDecoder()
        val iv = dec.decode(ivB64)
        val ciphertext = dec.decode(ciphertextB64)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(aesKeyBytes, "AES")
        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
        val decrypted = cipher.doFinal(ciphertext)
        return String(decrypted, StandardCharsets.UTF_8)
    }

    fun generateRandomHex(byteLen: Int = 32): String {
        val bytes = ByteArray(byteLen)
        secureRandom.nextBytes(bytes)
        return toHex(bytes)
    }

    fun bucketFrequencyHz(freqHz: Float): Int {
        val rounded = (Math.round(freqHz / 100.0) * 100).toInt()
        return rounded.coerceIn(200, 14000)
    }

    fun buildAnonymousStudyJson(
        studyId: String,
        clientEntryId: String,
        baselineTimestampMs: Long,
        entryTimestampMs: Long,
        settings: TherapySettings,
        loudness: Int,
        annoyance: Int,
        matchedSlDb: Int?,
        cumulativeMinutes: Int
    ): JSONObject {
        val avgPitch = (settings.leftTinnitusFreqHz + settings.rightTinnitusFreqHz) / 2f
        val dayOffset = max(0L, (entryTimestampMs - baselineTimestampMs) / 86_400_000L)
            .coerceAtMost(3650L)
            .toInt()
        return JSONObject().apply {
            put("study_id", studyId)
            put("client_entry_id", clientEntryId.take(32))
            put("day_offset", dayOffset)
            put("mode", if (settings.mode == TherapyMode.NOTCHED_NOISE) "notched" else "cr")
            put("spacing_model", if (settings.spacingModel == SpacingModel.ERB_TASS_2019) "erb" else "classic")
            put("freq_bucket_hz", bucketFrequencyHz(avgPitch))
            put("loudness", loudness.coerceIn(1, 10))
            put("annoyance", annoyance.coerceIn(1, 10))
            put("matched_sl_db", matchedSlDb?.coerceIn(0, 60) ?: JSONObject.NULL)
            put("cumulative_minutes", cumulativeMinutes.coerceIn(0, 500_000))
            put("consent_version", "v1")
        }
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun hkdfExpand32(prk: ByteArray, info: String): ByteArray {
        val infoBytes = info.toByteArray(StandardCharsets.UTF_8)
        val input = ByteArray(infoBytes.size + 1)
        System.arraycopy(infoBytes, 0, input, 0, infoBytes.size)
        input[infoBytes.size] = 0x01
        return hmacSha256(prk, input)
    }

    private fun toHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }
}
