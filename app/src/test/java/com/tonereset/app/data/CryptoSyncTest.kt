package com.tonereset.app.data

import com.tonereset.app.model.SpacingModel
import com.tonereset.app.model.TherapyMode
import com.tonereset.app.model.TherapySettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoSyncTest {

    @Test
    fun deriveAndDecrypt_matchesWebCryptoTestVectorBitForBit() {
        val code = "TR-7K9M-2P4X-8Q3V-5N6W-9R2T-4B8C-1D5F-3H7J"
        val keys = CryptoSync.deriveVaultKeys(code)

        assertEquals(
            "9afbd546e57d20a2bac96a552155a93114ee542d6164313e7ae029841c68d0c8",
            keys.vaultId
        )
        assertEquals(
            "5d589a1d8c9febc13749f51f7a25d6eeec53d8c0b3f255a21c8b4270400c143d",
            keys.authToken
        )

        val ivB64 = "OeXE6OobyBSTqWcc"
        val ciphertextB64 = "ZJowg8EAKFCLj3x3Lo3Aw/MFL/MjiWratAMQlstXSytL8mYC/OxumQ49hdX26MHnEgVhao+ASE7uFYy+Xor4qDwzMP8WYNBFYulURGIPF9BE+0cfNDi0KLNiSws42X9/6RKIzL86BbzSsG9OB/A1XDZ8/7+sVO66TEpUTEKFvJG5qyGsXDoy4aGKUxQN2CX6OIgGwqeYqH07Oy7tjt++ZjYGSFNFQf0Iw7VEBFdV3hIty9mopexySc9+F1QkVmLKuMWhf9f9CBjcIw+RBc4SlfXhMSzEeGPQ0l+mhiAlmCtW1qnOqx5A1te2iilKGBC1QQ=="

        val decryptedJson = CryptoSync.decryptVaultPayload(keys.aesKeyBytes, ivB64, ciphertextB64)
        val root = JSONObject(decryptedJson)
        assertEquals(6871, root.getJSONObject("settings").getInt("leftTinnitusFreqHz"))
        assertEquals(11, root.getJSONArray("symptoms").getJSONObject(0).getInt("matchedSlDb"))
    }

    @Test
    fun encryptDecryptRoundTrip_andWrongKeyRejection() {
        val code1 = CryptoSync.generateSyncCode()
        val code2 = CryptoSync.generateSyncCode()
        assertTrue(code1.startsWith("TR-"))
        assertNotEquals(code1, code2)

        val k1 = CryptoSync.deriveVaultKeys(code1)
        val k1Same = CryptoSync.deriveVaultKeys(code1.lowercase().replace("-", " "))
        assertEquals(k1.vaultId, k1Same.vaultId)
        assertEquals(k1.authToken, k1Same.authToken)

        val payload = """{"settings":{"leftTinnitusFreqHz":6871},"symptoms":[]}"""
        val blob = CryptoSync.encryptVaultPayload(k1.aesKeyBytes, payload)
        val decrypted = CryptoSync.decryptVaultPayload(k1Same.aesKeyBytes, blob.ivB64, blob.ciphertextB64)
        assertEquals(payload, decrypted)

        val wrongKeys = CryptoSync.deriveVaultKeys(code2)
        var failed = false
        try {
            CryptoSync.decryptVaultPayload(wrongKeys.aesKeyBytes, blob.ivB64, blob.ciphertextB64)
        } catch (_: Exception) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun buildAnonymousStudyJson_stripsNotesAndBucketsFrequencyTo100Hz() {
        val json = CryptoSync.buildAnonymousStudyJson(
            studyId = "a".repeat(64),
            clientEntryId = "17000001",
            baselineTimestampMs = 1_000_000L,
            entryTimestampMs = 1_000_000L + 3L * 86_400_000L,
            settings = TherapySettings(
                leftTinnitusFreqHz = 6871f,
                rightTinnitusFreqHz = 6871f,
                mode = TherapyMode.ACOUSTIC_CR,
                spacingModel = SpacingModel.CLASSIC_TASS_2012
            ),
            loudness = 6,
            annoyance = 5,
            matchedSlDb = 11,
            cumulativeMinutes = 120
        )
        assertEquals(3, json.getInt("day_offset"))
        assertEquals(6900, json.getInt("freq_bucket_hz"))
        assertEquals("cr", json.getString("mode"))
        assertEquals("classic", json.getString("spacing_model"))
        assertFalse(json.has("note"))
        assertFalse(json.has("timestampMs"))
    }
}
