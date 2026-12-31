package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.util.AppUpdater
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "Auth"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId == 0) return null
    return try {
        context.getString(resId).trim().takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }
}

fun getInstalledAuthSha1(context: Context): String? =
    AppUpdater.getInstalledSignatureSha1(context)

private fun isConfigOrPlayServicesRejection(raw: String?): Boolean {
    val msg = raw?.lowercase().orEmpty()
    if (msg.isBlank()) return false
    val markers = listOf(
        "28444",
        "developer console",
        "not set up correctly",
        "reauth",
        "sha",
        "signature",
        "misconfig",
        "caller is not allowed",
        "apiexception",
        "status code: 10",
        "status code: 16",
        "[16]",
        "[10]",
        "error",
        "failed",
        "package",
        "client_id",
        "oauth",
        "unrecognized",
        "unavailable",
        "cannot find a matching credential",
        "no credential"
    )
    return markers.any { msg.contains(it) }
}

private fun formatSignInFailureMessage(
    context: Context,
    prefix: String,
    rawDetail: String?,
    includeSha1Hint: Boolean
): String {
    val detail = rawDetail?.trim().orEmpty()
    val sha1 = if (includeSha1Hint) getInstalledAuthSha1(context) else null
    val base = if (detail.isNotEmpty()) "$prefix\n$detail" else prefix
    return if (!sha1.isNullOrBlank()) {
        "$base\n\nVerify this app's SHA-1 is added in Firebase Console for ${context.packageName}:\n$sha1"
    } else {
        base
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
): Job? {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return null
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return null
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return null
    }

    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val result = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(idToken, null)
                ).await()
                if (result.user != null || Firebase.auth.currentUser != null) {
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError(
            "Google Sign-In configuration missing: default_web_client_id not found. " +
                "Ensure app/google-services.json includes a Web OAuth client (client_type: 3)."
        )
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        val credential = try {
            credentialManager.getCredential(activity, request).credential
        } catch (e: GetCredentialCancellationException) {
            val rawMsg = e.errorMessage?.toString() ?: e.message
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: type=${e.type}, message=$rawMsg", e)
            if (isConfigOrPlayServicesRejection(rawMsg)) {
                onAuthError(
                    formatSignInFailureMessage(
                        context = context,
                        prefix = "Google Play Services rejected this sign-in attempt.",
                        rawDetail = rawMsg,
                        includeSha1Hint = true
                    )
                )
            } else {
                onAuthCancelled()
            }
            return@launch
        } catch (e: NoCredentialException) {
            val rawMsg = e.errorMessage?.toString() ?: e.message
            Log.w(TAG, "GetSignInWithGoogleOption returned NoCredentialException ($rawMsg); retrying with GetGoogleIdOption", e)
            val fallbackOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()
            val fallbackRequest = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackOption)
                .build()
            try {
                credentialManager.getCredential(activity, fallbackRequest).credential
            } catch (fe: GetCredentialCancellationException) {
                val fMsg = fe.errorMessage?.toString() ?: fe.message
                Log.w(TAG, "Fallback Google Sign-In cancelled: type=${fe.type}, message=$fMsg", fe)
                if (isConfigOrPlayServicesRejection(fMsg)) {
                    onAuthError(
                        formatSignInFailureMessage(
                            context = context,
                            prefix = "Google Play Services rejected this sign-in attempt.",
                            rawDetail = fMsg,
                            includeSha1Hint = true
                        )
                    )
                } else {
                    onAuthCancelled()
                }
                return@launch
            } catch (fe: CancellationException) {
                throw fe
            } catch (fe: Exception) {
                val fMsg = (fe as? GetCredentialException)?.errorMessage?.toString() ?: fe.localizedMessage
                Log.e(TAG, "Fallback Google Sign-In failed: $fMsg", fe)
                onAuthError(
                    formatSignInFailureMessage(
                        context = context,
                        prefix = "No eligible Google account credential was returned.",
                        rawDetail = fMsg ?: rawMsg,
                        includeSha1Hint = true
                    )
                )
                return@launch
            }
        } catch (e: GetCredentialProviderConfigurationException) {
            val rawMsg = e.errorMessage?.toString() ?: e.message
            Log.e(TAG, "Credential provider configuration error: $rawMsg", e)
            onAuthError(
                formatSignInFailureMessage(
                    context = context,
                    prefix = "Credential Manager is unavailable or misconfigured on this device.",
                    rawDetail = rawMsg,
                    includeSha1Hint = false
                )
            )
            return@launch
        } catch (e: GetCredentialUnsupportedException) {
            val rawMsg = e.errorMessage?.toString() ?: e.message
            Log.e(TAG, "Credential Manager unsupported: $rawMsg", e)
            onAuthError(
                formatSignInFailureMessage(
                    context = context,
                    prefix = "Google Sign-In via Credential Manager is not supported on this device.",
                    rawDetail = rawMsg,
                    includeSha1Hint = false
                )
            )
            return@launch
        } catch (e: GetCredentialException) {
            val rawMsg = e.errorMessage?.toString() ?: e.message
            Log.e(TAG, "Credential Manager error: type=${e.type}, message=$rawMsg", e)
            onAuthError(
                formatSignInFailureMessage(
                    context = context,
                    prefix = "Google Sign-In could not complete (${e.type}).",
                    rawDetail = rawMsg,
                    includeSha1Hint = true
                )
            )
            return@launch
        } catch (e: CancellationException) {
            // Rethrow so LeftCompositionCancellationException on AuthScreen unmount never logs as failure
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed before Firebase exchange", e)
            onAuthError(
                formatSignInFailureMessage(
                    context = context,
                    prefix = "Google Sign-In failed.",
                    rawDetail = e.localizedMessage,
                    includeSha1Hint = true
                )
            )
            return@launch
        }

        if (credential !is CustomCredential || credential.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            Log.e(TAG, "Unexpected credential type: ${credential.type}")
            onAuthError("Unexpected credential type received (${credential.type}).")
            return@launch
        }

        try {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val result = Firebase.auth.signInWithCredential(
                GoogleAuthProvider.getCredential(idToken, null)
            ).await()
            if (result.user != null || Firebase.auth.currentUser != null) {
                onAuthSuccess()
            } else {
                onAuthError("Google returned an account, but Firebase did not finish creating the session. Please try again.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "Firebase Auth rejected Google ID token: code=${e.errorCode}, message=${e.message}", e)
            onAuthError(
                formatSignInFailureMessage(
                    context = context,
                    prefix = "Firebase Sign-In failed (${e.errorCode}).",
                    rawDetail = e.localizedMessage,
                    includeSha1Hint = e.errorCode.contains("CREDENTIAL", ignoreCase = true) ||
                        e.errorCode.contains("APP_NOT_AUTHORIZED", ignoreCase = true) ||
                        e.errorCode.contains("INVALID", ignoreCase = true)
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Firebase signInWithCredential failed", e)
            onAuthError(
                formatSignInFailureMessage(
                    context = context,
                    prefix = "Could not complete Firebase Sign-In.",
                    rawDetail = e.localizedMessage,
                    includeSha1Hint = true
                )
            )
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
