package com.example.data.firestore

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.PcAccessConfig
import com.example.data.model.PcAccessSecurity
import com.example.data.model.PcSession
import com.example.data.model.PcSessionStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PcAccessRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireMatchingUid(expectedUid: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")
        check(uid == expectedUid) { "Active account changed; please retry." }
        return uid
    }

    private fun configRef(userId: String) =
        db.collection("users").document(userId).collection("pc_access_config").document("default")

    private fun sessionsCol(userId: String) =
        db.collection("users").document(userId).collection("pc_sessions")

    fun observeConfig(userId: String): Flow<PcAccessConfig?> =
        configRef(userId).snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(
                    PcAccessConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w("PcAccessRepo", "Config stream error: ${error.message}")
                emit(null)
            }

    fun observeSessions(userId: String): Flow<List<PcSession>> =
        sessionsCol(userId).snapshots()
            .map { snap ->
                snap.toObjects(
                    PcSession::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { maxOf(it.requestedAtMs, it.lastSeenAtMs, it.approvedAtMs) }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w("PcAccessRepo", "Sessions stream error: ${error.message}")
                emit(emptyList())
            }

    suspend fun setEnabled(
        userId: String,
        ownerEmail: String,
        enabled: Boolean,
        existingCreatedAt: Any?
    ): Result<Unit> = runCatching {
        val uid = requireMatchingUid(userId)
        val ref = configRef(uid)
        val snap = ref.get().await()
        val payload = hashMapOf<String, Any>(
            "enabled" to enabled,
            "ownerEmail" to ownerEmail.ifBlank { PcAccessSecurity.OWNER_EMAIL }.take(160),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!snap.exists()) {
            payload["userId"] = uid
            payload["pairingCodeHash"] = ""
            payload["pairingExpiresAt"] = 0L
            payload["createdAt"] = existingCreatedAt ?: FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            ref.set(payload, SetOptions.merge()).await()
        }
        Unit
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun publishPairingCode(
        userId: String,
        ownerEmail: String,
        enabled: Boolean,
        codeHash: String,
        expiresAtMs: Long
    ): Result<Unit> = runCatching {
        val uid = requireMatchingUid(userId)
        val ref = configRef(uid)
        val snap = ref.get().await()
        val payload = hashMapOf<String, Any>(
            "enabled" to enabled,
            "pairingCodeHash" to codeHash.take(128),
            "pairingExpiresAt" to expiresAtMs,
            "ownerEmail" to ownerEmail.ifBlank { PcAccessSecurity.OWNER_EMAIL }.take(160),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!snap.exists()) {
            payload["userId"] = uid
            payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            ref.set(payload, SetOptions.merge()).await()
        }
        Unit
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun updateSessionStatus(
        userId: String,
        sessionId: String,
        newStatus: PcSessionStatus,
        approvedVia: String = ""
    ): Result<Unit> = runCatching {
        val uid = requireMatchingUid(userId)
        val now = System.currentTimeMillis()
        val expires = if (newStatus == PcSessionStatus.APPROVED) now + PcAccessSecurity.SESSION_TTL_MS else 0L
        val payload = hashMapOf<String, Any>(
            "status" to newStatus.name,
            "approvedVia" to if (newStatus == PcSessionStatus.APPROVED) approvedVia.ifBlank { "POPUP" } else "",
            "approvedAtMs" to if (newStatus == PcSessionStatus.APPROVED) now else 0L,
            "expiresAtMs" to expires,
            "lastSeenAtMs" to now,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        sessionsCol(uid).document(sessionId).set(payload, SetOptions.merge()).await()
        Unit
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> = runCatching {
        val uid = requireMatchingUid(userId)
        sessionsCol(uid).document(sessionId).delete().await()
        Unit
    }.onFailure { if (it is CancellationException) throw it }
}
