package com.example

import com.example.domain.MessageFormatter
import com.example.domain.PhoneNumberNormalizer
import com.example.domain.SmsSegmentCalculator
import com.example.model.AppLanguage
import com.example.model.EmergencyContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DharuraDomainUnitTest {

    @Test
    fun `normalizes phone numbers preserving leading plus and stripping formatting`() {
        assertEquals("+255712000001", PhoneNumberNormalizer.normalize(" +255 712-000 (001) "))
        assertEquals("0712000001", PhoneNumberNormalizer.normalize("0712 000 001"))
        assertTrue(PhoneNumberNormalizer.isValid("+255712000001"))
        assertFalse(PhoneNumberNormalizer.isValid("12345"))
    }

    @Test
    fun `detects duplicate phone numbers after normalization`() {
        val existing = listOf(
            EmergencyContact(id = "1", name = "William", phone = "+255712000001")
        )
        assertTrue(PhoneNumberNormalizer.isDuplicate(existing, "+255 712-000-001"))
        assertFalse(PhoneNumberNormalizer.isDuplicate(existing, "+255712000002"))
    }

    @Test
    fun `calculates GSM-7 single and multi-segment SMS boundaries accurately`() {
        val shortMsg = "Hey, I am in this location and I have an emergency."
        val shortInfo = SmsSegmentCalculator.calculate(shortMsg)
        assertFalse(shortInfo.isUnicode)
        assertEquals(1, shortInfo.segmentCount)
        assertEquals(160, shortInfo.currentLimit)

        val longGsm = "A".repeat(161)
        val longInfo = SmsSegmentCalculator.calculate(longGsm)
        assertFalse(longInfo.isUnicode)
        assertEquals(2, longInfo.segmentCount)
        assertEquals(306, longInfo.currentLimit)
    }

    @Test
    fun `calculates Unicode UCS-2 SMS segments accurately`() {
        val unicodeShort = "Dharura! Niko hapa \uD83C\uDD98"
        val shortInfo = SmsSegmentCalculator.calculate(unicodeShort)
        assertTrue(shortInfo.isUnicode)
        assertEquals(1, shortInfo.segmentCount)
        assertEquals(70, shortInfo.currentLimit)

        val unicodeLong = "Dharura \uD83D\uDEA8 " + "a".repeat(70)
        val longInfo = SmsSegmentCalculator.calculate(unicodeLong)
        assertTrue(longInfo.isUnicode)
        assertEquals(2, longInfo.segmentCount)
        assertEquals(134, longInfo.currentLimit)
    }

    @Test
    fun `formats Phase 1 and Phase 2 bilingual offline SMS with Maps links`() {
        val phase1En = MessageFormatter.buildPhase1Sms(
            baseMessage = "Emergency help needed",
            language = AppLanguage.EN
        )
        assertTrue(phase1En.contains("Locating GPS"))

        val phase1SwCached = MessageFormatter.buildPhase1Sms(
            baseMessage = "Nina dharura",
            language = AppLanguage.SW,
            recentCachedLat = -6.7924,
            recentCachedLng = 39.2083,
            recentCachedAccuracy = 15f
        )
        assertTrue(phase1SwCached.contains("https://maps.google.com/?q=-6.792400,39.208300"))
        assertTrue(phase1SwCached.contains("Eneo:"))

        val phase2En = MessageFormatter.buildPhase2LocationSms(
            lat = -4.8769,
            lng = 29.6267,
            accuracyMeters = 12.4f,
            timestampMillis = 1_700_000_000_000L,
            language = AppLanguage.EN,
            isCachedFallback = false
        )
        assertTrue(phase2En.contains("Emergency Location Update"))
        assertTrue(phase2En.contains("https://maps.google.com/?q=-4.876900,29.626700"))
        assertTrue(phase2En.contains("~12m"))
    }
}
