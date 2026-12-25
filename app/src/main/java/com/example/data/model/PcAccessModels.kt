package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.security.MessageDigest
import java.security.SecureRandom

enum class PcSessionStatus { PENDING, APPROVED, DENIED, REVOKED }

@Keep
@IgnoreExtraProperties
data class PcAccessConfig(
    @DocumentId val id: String = "default",
    val userId: String = "",
    val enabled: Boolean = true,
    val pairingCodeHash: String = "",
    val pairingExpiresAt: Long = 0L,
    val ownerEmail: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PcSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceLabel: String = "",
    val matchCode: String = "",
    val status: String = PcSessionStatus.PENDING.name,
    val approvedVia: String = "",
    val requestedAtMs: Long = 0L,
    val approvedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val lastSeenAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val statusEnum: PcSessionStatus
        get() = PcSessionStatus.entries.firstOrNull { it.name.equals(status, ignoreCase = true) }
            ?: PcSessionStatus.PENDING
}

object PcAccessSecurity {
    const val OWNER_EMAIL = "sachin.nwl@gmail.com"
    const val PAIRING_CODE_TTL_MS = 10L * 60L * 1000L
    const val SESSION_TTL_MS = 12L * 60L * 60L * 1000L

    private val rng = SecureRandom()

    fun generateSixDigitCode(): String {
        val value = rng.nextInt(1_000_000)
        return value.toString().padStart(6, '0')
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun buildGitHubPagesUrl(repoInput: String): String {
        val source = repoInput.trim().ifBlank { com.example.util.AppUpdater.DEFAULT_GITHUB_REPO }
        val cleaned = source
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
        val parts = cleaned.split('/')
        if (parts.size < 2) return com.example.util.AppUpdater.DEFAULT_PAGES_URL
        val owner = parts[0].trim()
        val repo = parts[1].trim()
        if (owner.isBlank() || repo.isBlank()) return com.example.util.AppUpdater.DEFAULT_PAGES_URL
        return "https://${owner.lowercase()}.github.io/$repo/"
    }

    fun buildAuthorizedDomain(repoInput: String): String {
        val source = repoInput.trim().ifBlank { com.example.util.AppUpdater.DEFAULT_GITHUB_REPO }
        val cleaned = source
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
        val owner = cleaned.split('/').firstOrNull()?.trim().orEmpty()
        return if (owner.isBlank()) "sachinnwl.github.io" else "${owner.lowercase()}.github.io"
    }
}
