package com.yazan.core.safety

data class ConfirmationRequest(
    val actionType: String,
    val summaryAr: String,
    val commandPreview: String,
)

/**
 * Single-sentence dry-run confirmation gate strictly for sensitive/destructive actions.
 * Normal commands execute immediately with zero friction.
 */
object DryRunConfirm {
    private val destructiveShellPatterns = listOf(
        Regex("""\brm\s+-[a-z]*r""", RegexOption.IGNORE_CASE),
        Regex("""\bpm\s+uninstall\b""", RegexOption.IGNORE_CASE),
        Regex("""\bpm\s+clear\b""", RegexOption.IGNORE_CASE),
        Regex("""\bsettings\s+put\s+(global|secure|system)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bformat\b|\bmkfs\b|\bdd\s+if=""", RegexOption.IGNORE_CASE),
    )

    fun inspectShellCommand(command: String): ConfirmationRequest? {
        val trimmed = command.trim()
        if (destructiveShellPatterns.any { it.containsMatchIn(trimmed) }) {
            return ConfirmationRequest(
                actionType = "sensitive_shell",
                summaryAr = "سأنفّذ أمراً حساساً على النظام: ${trimmed.take(80)} — موافق؟",
                commandPreview = trimmed,
            )
        }
        return null
    }

    fun inspectMessageSend(recipient: String, body: String): ConfirmationRequest {
        return ConfirmationRequest(
            actionType = "send_message",
            summaryAr = "سأرسل رسالة إلى $recipient: «${body.take(80)}» — موافق؟",
            commandPreview = "TO=$recipient | $body",
        )
    }
}
