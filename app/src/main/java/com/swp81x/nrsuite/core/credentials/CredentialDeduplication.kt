package com.swp81x.nrsuite.core.credentials

/** Stable identity for an exactly duplicate credential result. */
fun credentialDuplicateKey(session: CredentialSession): String = buildString {
    append(session.source.name)
    append('|')
    append(session.ssid.trim().lowercase())
    append('|')
    append(session.bssid.uppercase().replace(":", "").replace("-", "").trim())
    append('|')
    session.credentials
        .map { credential ->
            buildString {
                append(credential.status.name)
                append(':')
                append(credential.source.name)
                append(':')
                append(credential.value)
                append(':')
                append(
                    credential.details.toSortedMap().entries.joinToString(";") {
                        "${it.key}=${it.value}"
                    },
                )
            }
        }
        .sorted()
        .joinTo(this, ",")
}

fun hideDuplicateCredentialSessions(
    sessions: List<CredentialSession>,
): List<CredentialSession> = sessions.distinctBy(::credentialDuplicateKey)

fun duplicateCredentialSessionCount(sessions: List<CredentialSession>): Int =
    sessions.size - hideDuplicateCredentialSessions(sessions).size
