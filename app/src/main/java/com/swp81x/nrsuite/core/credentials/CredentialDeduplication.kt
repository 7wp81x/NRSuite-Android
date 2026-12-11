package com.swp81x.nrsuite.core.credentials

private fun normalizedTargetKey(session: CredentialSession): String =
    session.ssid.trim().lowercase() + "|" +
        session.bssid.uppercase().replace(":", "").replace("-", "").trim()

/**
 * Stable identity for duplicate credential results.
 *
 * Source, capture details, timestamps, and credential source are deliberately
 * excluded so the same target/password recovered through Evil Twin, WPA
 * Cracker, or WPS Pixie is treated as one logical result. The caller keeps the
 * newest session from each duplicate group.
 */
fun credentialDuplicateKey(session: CredentialSession): String {
    val correctValues = session.credentials
        .filter { it.status == CredentialStatus.CORRECT }
        .map { it.value }
        .distinct()
        .sorted()
    val identity = if (correctValues.isNotEmpty()) {
        "correct:" + correctValues.joinToString(",")
    } else {
        "all:" + session.credentials
            .map { "${it.status.name}:${it.value}" }
            .distinct()
            .sorted()
            .joinToString(",")
    }
    return normalizedTargetKey(session) + "|" + identity
}

fun hideDuplicateCredentialSessions(
    sessions: List<CredentialSession>,
): List<CredentialSession> = sessions.distinctBy(::credentialDuplicateKey)

fun duplicateCredentialSessionCount(sessions: List<CredentialSession>): Int =
    sessions.size - hideDuplicateCredentialSessions(sessions).size
