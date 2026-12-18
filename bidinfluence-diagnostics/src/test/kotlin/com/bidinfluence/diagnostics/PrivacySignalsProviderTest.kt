package com.bidinfluence.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacySignalsProviderTest {

    @Test
    fun emptyPreferencesProduceAnEmptyPayload() {
        val provider = PrivacySignalsProvider.fromSnapshot(emptyMap())
        val signals = provider.read()

        assertNull(signals.tcString)
        assertNull(signals.gdprApplies)
        assertNull(signals.gppString)
        assertTrue(signals.gppSectionIds.isEmpty())
        assertNull(signals.usPrivacy)
        assertFalse(provider.hasActiveConsent())
        assertEquals("""{"regs":{"ext":{}},"user":{"ext":{}}}""", provider.toOpenRtbPayload())
    }

    @Test
    fun gdprAppliesStoredAsIntIsRead() {
        val provider = PrivacySignalsProvider.fromSnapshot(
            mapOf(
                PrivacySignalsProvider.GDPR_APPLIES to 1,
                PrivacySignalsProvider.TC_STRING to "CPxxTest",
            ),
        )

        assertEquals(1, provider.read().gdprApplies)
        assertEquals("CPxxTest", provider.read().tcString)
        assertTrue(provider.hasActiveConsent())
        assertTrue(provider.toOpenRtbPayload().contains(""""gdpr":1"""))
        assertTrue(provider.toOpenRtbPayload().contains(""""consent":"CPxxTest""""))
    }

    @Test
    fun gdprAppliesStoredAsStringDoesNotThrow() {
        val provider = PrivacySignalsProvider.fromSnapshot(
            mapOf(PrivacySignalsProvider.GDPR_APPLIES to "1"),
        )

        assertEquals(1, provider.read().gdprApplies)
        assertEquals(0, PrivacySignalsProvider.parseGdprApplies("0"))
        assertNull(PrivacySignalsProvider.parseGdprApplies("yes"))
        assertNull(PrivacySignalsProvider.parseGdprApplies(2))
    }

    @Test
    fun gppStringAndSectionIdsAreCopiedToRegsAndUser() {
        val provider = PrivacySignalsProvider.fromSnapshot(
            mapOf(
                PrivacySignalsProvider.GPP_STRING to "DBABMA~",
                PrivacySignalsProvider.GPP_SID to "2_6",
                PrivacySignalsProvider.US_PRIVACY to "1YNN",
            ),
        )
        val payload = provider.toOpenRtbPayload()

        assertEquals(listOf(2, 6), provider.read().gppSectionIds)
        assertTrue(provider.hasActiveConsent())
        assertTrue(payload.contains(""""gpp":"DBABMA~""""))
        assertTrue(payload.contains(""""gpp_sid":[2,6]"""))
        assertTrue(payload.contains(""""us_privacy":"1YNN""""))
        assertEquals(2, payload.split(""""gpp":"DBABMA~"""").size - 1)
    }

    @Test
    fun gppSectionIdsAcceptAStringSet() {
        assertEquals(
            setOf(7, 8),
            PrivacySignalsProvider.parseGppSectionIds(setOf("7", "8")).toSet(),
        )
    }
}
