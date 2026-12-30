package com.example.cloud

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
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "GoogleAuthManager"

data class CloudAccountState(
    val uid: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null,
    val isConnecting: Boolean = false
) {
    val isSignedIn: Boolean get() = !uid.isNullOrBlank()
}

fun Context?.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

class GoogleAuthManager(private val appContext: Context) {

    private val auth get() = Firebase.auth
    private val credentialManager = CredentialManager.create(appContext)

    private val _accountState = MutableStateFlow(readCurrentAccountState())
    val accountState: StateFlow<CloudAccountState> = _accountState.asStateFlow()

    fun refreshAccountState(): CloudAccountState {
        val next = readCurrentAccountState()
        _accountState.value = next
        return next
    }

    private fun readCurrentAccountState(): CloudAccountState {
        val user = runCatching { auth.currentUser }.getOrNull() ?: return CloudAccountState()
        return user.toAccountState()
    }

    private fun FirebaseUser.toAccountState(): CloudAccountState = CloudAccountState(
        uid = uid,
        displayName = displayName?.takeIf { it.isNotBlank() },
        email = email?.takeIf { it.isNotBlank() },
        photoUrl = photoUrl?.toString()?.takeIf { it.isNotBlank() },
        isConnecting = false
    )

    suspend fun attemptAutoSignIn(activityContext: Context): Result<CloudAccountState?> {
        val existing = runCatching { auth.currentUser }.getOrNull()
        if (existing != null && existing.uid.isNotBlank()) {
            val state = existing.toAccountState()
            _accountState.value = state
            return Result.success(state)
        }

        val activity = activityContext.findActivity() ?: return Result.success(null)
        val webClientId = runCatching {
            appContext.getString(R.string.default_web_client_id)
        }.getOrNull().orEmpty()
        if (webClientId.isBlank()) return Result.success(null)

        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            val idToken = extractGoogleIdToken(result.credential) ?: return Result.success(null)
            val signedIn = signInWithFirebase(idToken)
            Result.success(signedIn)
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            Result.success(null)
        } catch (_: GetCredentialCancellationException) {
            Result.success(null)
        } catch (e: GetCredentialException) {
            Log.d(TAG, "Silent Google sign-in unavailable: ${e.message}")
            Result.success(null)
        } catch (e: Exception) {
            Log.w(TAG, "Silent Google sign-in failed", e)
            Result.success(null)
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): Result<CloudAccountState> {
        val activity = activityContext.findActivity()
            ?: return Result.failure(IllegalStateException("Não foi possível abrir a tela de login do Google."))

        val webClientId = runCatching {
            appContext.getString(R.string.default_web_client_id)
        }.getOrNull().orEmpty()
        if (webClientId.isBlank()) {
            return Result.failure(IllegalStateException("Configuração OAuth do Google ausente neste pacote."))
        }

        _accountState.value = _accountState.value.copy(isConnecting = true)

        return try {
            val option = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            val result = credentialManager.getCredential(activity, request)
            val idToken = extractGoogleIdToken(result.credential)
                ?: throw IllegalStateException("Credencial do Google inválida.")
            val state = signInWithFirebase(idToken)
            Result.success(state)
        } catch (e: CancellationException) {
            _accountState.value = readCurrentAccountState()
            throw e
        } catch (_: GetCredentialCancellationException) {
            _accountState.value = readCurrentAccountState()
            Result.failure(GoogleSignInCancelledException())
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Google CredentialManager failed", e)
            _accountState.value = readCurrentAccountState()
            Result.failure(
                IllegalStateException(
                    "Não foi possível vincular a conta Google agora. Tente novamente."
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            _accountState.value = readCurrentAccountState()
            Result.failure(e)
        }
    }

    private fun extractGoogleIdToken(credential: androidx.credentials.Credential): String? {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return GoogleIdTokenCredential.createFrom(credential.data).idToken
        }
        return null
    }

    private suspend fun signInWithFirebase(idToken: String): CloudAccountState {
        val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
        val authResult = auth.signInWithCredential(firebaseCred).await()
        val user = authResult.user
            ?: throw IllegalStateException("Falha ao autenticar conta Google no Firebase.")
        val state = user.toAccountState()
        _accountState.value = state
        return state
    }

    suspend fun signOut(beforeFirebaseSignOut: suspend () -> Unit = {}) {
        withContext(NonCancellable) {
            runCatching { beforeFirebaseSignOut() }
            runCatching { auth.signOut() }
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
            _accountState.value = CloudAccountState()
        }
    }
}

class GoogleSignInCancelledException : Exception("Login cancelado pelo usuário.")
