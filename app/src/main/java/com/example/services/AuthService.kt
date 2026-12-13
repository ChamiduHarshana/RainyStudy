package com.example.services

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthSession {
    data object Loading : AuthSession
    data object SignedOut : AuthSession
    data class Guest(
        val guestId: String = GUEST_USER_ID,
        val displayName: String = "Guest Learner",
    ) : AuthSession

    data class Google(
        val uid: String,
        val displayName: String,
        val email: String,
        val photoUrl: String?,
    ) : AuthSession

    val sessionKey: String
        get() = when (this) {
            Loading -> "loading"
            SignedOut -> "signed_out"
            is Guest -> guestId
            is Google -> uid
        }

    val isGuest: Boolean
        get() = this is Guest

    companion object {
        const val GUEST_USER_ID = "guest_local"
    }
}

sealed interface AuthActionResult {
    data class Success(val session: AuthSession) : AuthActionResult
    data class Cancelled(val message: String) : AuthActionResult
    data class Error(val message: String) : AuthActionResult
}

interface AuthService {
    val sessionState: StateFlow<AuthSession>
    suspend fun signInWithGoogle(activityContext: Context, credentialManager: CredentialManager): AuthActionResult
    suspend fun continueAsGuest(): AuthSession.Guest
    suspend fun signOut(credentialManager: CredentialManager)
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class FirebaseGuestAuthService(
    private val preferences: LocalPreferencesService,
    private val auth: FirebaseAuth = Firebase.auth,
) : AuthService {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val firebaseUserFlow: Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser)
        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    override val sessionState: StateFlow<AuthSession> = combine(
        firebaseUserFlow,
        preferences.guestSessionFlow,
    ) { firebaseUser, isGuestSaved ->
        when {
            firebaseUser != null -> AuthSession.Google(
                uid = firebaseUser.uid,
                displayName = firebaseUser.displayName?.ifBlank { "Rainy Scholar" } ?: "Rainy Scholar",
                email = firebaseUser.email.orEmpty(),
                photoUrl = firebaseUser.photoUrl?.toString(),
            )
            isGuestSaved -> AuthSession.Guest()
            else -> AuthSession.SignedOut
        }
    }.stateIn(
        scope = serviceScope,
        started = SharingStarted.Eagerly,
        initialValue = initialStartupSession(),
    )

    private fun initialStartupSession(): AuthSession {
        val user = auth.currentUser
        return if (user != null) {
            AuthSession.Google(
                uid = user.uid,
                displayName = user.displayName?.ifBlank { "Rainy Scholar" } ?: "Rainy Scholar",
                email = user.email.orEmpty(),
                photoUrl = user.photoUrl?.toString(),
            )
        } else {
            AuthSession.Loading
        }
    }

    override suspend fun signInWithGoogle(
        activityContext: Context,
        credentialManager: CredentialManager,
    ): AuthActionResult {
        val activity = activityContext.findActivity()
            ?: return AuthActionResult.Error("Unable to launch Google Sign-In from this screen.")

        val clientId = try {
            activityContext.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return AuthActionResult.Error("Google Sign-In configuration is missing on this build.")
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val signedInUser = authResult.user ?: auth.currentUser
                if (signedInUser != null) {
                    preferences.setGuestSessionActive(false)
                    AuthActionResult.Success(
                        AuthSession.Google(
                            uid = signedInUser.uid,
                            displayName = signedInUser.displayName?.ifBlank { "Rainy Scholar" } ?: "Rainy Scholar",
                            email = signedInUser.email.orEmpty(),
                            photoUrl = signedInUser.photoUrl?.toString(),
                        )
                    )
                } else {
                    AuthActionResult.Error("Google Sign-In completed, but no user profile was returned.")
                }
            } else {
                AuthActionResult.Error("Unsupported credential type returned by Google Sign-In.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            AuthActionResult.Cancelled(
                "Google Sign-In was cancelled. You can try again or continue as Guest."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            AuthActionResult.Error(
                e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Couldn't complete Google Sign-In. Please check your connection or continue as Guest."
            )
        }
    }

    override suspend fun continueAsGuest(): AuthSession.Guest {
        preferences.setGuestSessionActive(true)
        return AuthSession.Guest()
    }

    override suspend fun signOut(credentialManager: CredentialManager) {
        withContext(NonCancellable) {
            preferences.setGuestSessionActive(false)
            if (auth.currentUser != null) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    auth.signOut()
                }
            }
        }
    }

    private companion object {
        const val TAG = "Auth"
    }
}
