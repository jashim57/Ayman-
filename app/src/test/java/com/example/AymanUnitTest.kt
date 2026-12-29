package com.example

import com.example.data.InternationalCountryCodes
import com.example.data.buildChatId
import com.example.ui.auth.PhoneOtpManager
import com.example.ui.components.formatDurationSeconds
import com.example.ui.theme.BengaliStrings
import com.example.ui.theme.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AymanUnitTest {

    @Test
    fun buildChatId_isDeterministicRegardlessOfOrder() {
        val id1 = buildChatId("uid_alpha", "uid_zeta")
        val id2 = buildChatId("uid_zeta", "uid_alpha")
        assertEquals(id1, id2)
        assertEquals("uid_alpha_uid_zeta", id1)
    }

    @Test
    fun normalizeInternationalPhone_handlesLocalLeadingZeroAndPlusPrefix() {
        assertEquals(
            "+8801712345678",
            PhoneOtpManager.normalizeInternationalPhone("+880", "01712-345 678")
        )
        assertEquals(
            "+14155550199",
            PhoneOtpManager.normalizeInternationalPhone("+880", "+1 (415) 555-0199")
        )
        assertEquals(
            "+447700900123",
            PhoneOtpManager.normalizeInternationalPhone("44", "07700 900123")
        )
    }

    @Test
    fun isValidE164_validatesInternationalFormats() {
        assertTrue(PhoneOtpManager.isValidE164("+8801712345678"))
        assertTrue(PhoneOtpManager.isValidE164("+14155550199"))
        assertTrue(PhoneOtpManager.isValidE164("+447700900123"))
        assertFalse(PhoneOtpManager.isValidE164("01712345678"))
        assertFalse(PhoneOtpManager.isValidE164("+0123456"))
        assertFalse(PhoneOtpManager.isValidE164("+123"))
        assertFalse(PhoneOtpManager.isValidE164("+12345678901234567"))
    }

    @Test
    fun formatDurationSeconds_formatsMinutesAndSeconds() {
        assertEquals("00:00", formatDurationSeconds(0L))
        assertEquals("00:09", formatDurationSeconds(9L))
        assertEquals("01:05", formatDurationSeconds(65L))
        assertEquals("12:30", formatDurationSeconds(750L))
    }

    @Test
    fun internationalCountryCodes_includesKeyRegions() {
        val codes = InternationalCountryCodes.map { it.dialCode }.toSet()
        assertTrue("+880" in codes)
        assertTrue("+1" in codes)
        assertTrue("+44" in codes)
        assertTrue("+91" in codes)
    }

    @Test
    fun localizationStrings_englishAndBengaliNonEmpty() {
        assertTrue(EnglishStrings.verifyPhoneOtp.isNotBlank())
        assertTrue(BengaliStrings.verifyPhoneOtp.isNotBlank())
        assertTrue(EnglishStrings.deleteAccount.isNotBlank())
        assertTrue(BengaliStrings.deleteAccount.isNotBlank())
        assertTrue(EnglishStrings.networkOfflineBanner.isNotBlank())
        assertTrue(BengaliStrings.networkOfflineBanner.isNotBlank())
    }
}
