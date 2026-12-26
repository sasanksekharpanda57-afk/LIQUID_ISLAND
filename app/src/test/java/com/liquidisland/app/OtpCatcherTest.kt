package com.liquidisland.app

import com.liquidisland.app.modules.OtpCatcherManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpCatcherTest {

    @Test
    fun extractOtp_matchesSixDigitCodeAfterKeyword() {
        assertEquals("482913", OtpCatcherManager.extractOtp("Bank Alert", "Your OTP is 482913. Do not share."))
        assertEquals("9012", OtpCatcherManager.extractOtp("Sign in", "Verification code: 9012"))
    }

    @Test
    fun extractOtp_matchesCodeBeforeKeyword() {
        assertEquals("77421", OtpCatcherManager.extractOtp("WhatsApp", "77421 is your verification code"))
    }

    @Test
    fun extractOtp_ignoresNonOtpMessagesAndCurrencyAmounts() {
        assertNull(OtpCatcherManager.extractOtp("Reminder", "Meeting at 1030 tomorrow"))
        assertNull(OtpCatcherManager.extractOtp("Bank Alert", "Paid Rs. 1250 using UPI. No code needed."))
        assertNull(OtpCatcherManager.extractOtp("Receipt", "Your order #4829132110 has shipped"))
    }
}
