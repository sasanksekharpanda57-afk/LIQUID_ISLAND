package com.liquidisland.app.modules

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class OtpPillState(
    val code: String = "",
    val sourceLabel: String = "",
    val detectedAtMs: Long = 0L
) {
    val isActive: Boolean get() = code.isNotBlank()
}

/**
 * 100% offline local OTP parser & ephemeral pill state.
 * Never makes any network calls and auto-dismisses immediately after copying.
 */
object OtpCatcherManager {
    private const val AUTO_EXPIRE_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var expireJob: Job? = null

    private val _otpState = MutableStateFlow(OtpPillState())
    val otpState: StateFlow<OtpPillState> = _otpState.asStateFlow()

    @Volatile
    private var enabled = true

    private val otpKeywordRegex = Regex(
        pattern = """\b(otp|one[- ]?time|verification|verify|code|passcode|pin|login|auth|security|2fa|mfa|secret|mpin|cvv)\b""",
        option = RegexOption.IGNORE_CASE
    )

    // Code right after keyword (e.g., "OTP is 482913", "verification code: 1234", "use 784512")
    private val codeAfterKeywordRegex = Regex(
        pattern = """(?i)(?:otp|one[- ]?time(?:\s+password|\s+code)?|verification(?:\s+code)?|verify(?:\s+code)?|passcode|login\s+code|security\s+code|auth(?:entication)?\s+code|code|pin|2fa|mfa)[^\d]{0,24}(?<!\d)(\d{4,6})(?!\d)"""
    )

    // Code right before keyword (e.g., "482913 is your verification code")
    private val codeBeforeKeywordRegex = Regex(
        pattern = """(?i)(?<!\d)(\d{4,6})(?!\d)[^\d]{0,24}(?:is\s+your\s+)?(?:otp|one[- ]?time|verification|verify|passcode|code|pin|2fa|mfa)"""
    )

    // Reject obvious currency prefixes immediately before digits
    private val currencyPrefixRegex = Regex("""(?i)(?:rs\.?|inr|usd|eur|\$|₹|€|£)\s*$""")

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
        if (!isEnabled) {
            dismiss()
        }
    }

    fun inspectNotification(title: String, body: String, sourceLabel: String) {
        if (!enabled) return
        val code = extractOtp(title, body) ?: return
        val current = _otpState.value
        if (current.code == code && (System.currentTimeMillis() - current.detectedAtMs) < 5_000L) {
            return
        }
        _otpState.value = OtpPillState(
            code = code,
            sourceLabel = sourceLabel.ifBlank { "Message" },
            detectedAtMs = System.currentTimeMillis()
        )
        expireJob?.cancel()
        expireJob = scope.launch {
            delay(AUTO_EXPIRE_MS)
            _otpState.value = OtpPillState()
        }
    }

    fun copyAndDismiss(context: Context): Boolean {
        val code = _otpState.value.code
        if (code.isBlank()) return false
        val copied = ClipboardCatcherManager.copySnippet(context, code, showToast = true)
        dismiss()
        return copied
    }

    fun dismiss() {
        expireJob?.cancel()
        expireJob = null
        _otpState.value = OtpPillState()
    }

    /**
     * Pure local regex extraction for 4-6 digit OTP codes from notification text.
     */
    internal fun extractOtp(title: String, body: String): String? {
        val combined = "$title $body".trim()
        if (combined.length < 4 || !otpKeywordRegex.containsMatchIn(combined)) {
            return null
        }

        // 1. Prefer code immediately following an OTP keyword.
        codeAfterKeywordRegex.findAll(combined).forEach { match ->
            val digits = match.groupValues.getOrNull(1).orEmpty()
            if (isValidCandidate(combined, match.range.first, match.groupValues[1], match.value)) {
                return digits
            }
        }

        // 2. Try code immediately preceding an OTP keyword.
        codeBeforeKeywordRegex.findAll(combined).forEach { match ->
            val digits = match.groupValues.getOrNull(1).orEmpty()
            if (isValidCandidate(combined, match.range.first, digits, match.value)) {
                return digits
            }
        }

        return null
    }

    private fun isValidCandidate(
        fullText: String,
        matchStart: Int,
        digits: String,
        matchText: String
    ): Boolean {
        if (digits.length !in 4..6) return false
        val digitsIndex = matchText.indexOf(digits)
        if (digitsIndex >= 0) {
            val absoluteStart = (matchStart + digitsIndex).coerceAtLeast(0)
            val prefix = fullText.substring((absoluteStart - 6).coerceAtLeast(0), absoluteStart)
            if (currencyPrefixRegex.containsMatchIn(prefix)) return false
        }
        return true
    }
}
