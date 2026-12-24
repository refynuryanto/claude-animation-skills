package com.tebakbola.app.ui.auth

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.tebakbola.app.BuildConfig
import java.security.MessageDigest
import java.util.UUID

data class GoogleToken(val idToken: String, val rawNonce: String)

class GoogleSignInException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Google menerima hash nonce, Supabase menerima nilai aslinya: token curian tak bisa dipakai ulang. */
suspend fun requestGoogleToken(activity: Activity): GoogleToken? {
    if (BuildConfig.DEMO) return GoogleToken("demo", "demo")
    val rawNonce = UUID.randomUUID().toString()
    val hashedNonce = MessageDigest.getInstance("SHA-256").digest(rawNonce.toByteArray())
        .joinToString("") { "%02x".format(it) }
    val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).setNonce(hashedNonce).build()
    val credential = try {
        CredentialManager.create(activity)
            .getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
            .credential
    } catch (_: GetCredentialCancellationException) {
        return null
    } catch (e: GetCredentialException) {
        throw GoogleSignInException("Login Google gagal. Pastikan ada akun Google di perangkat ini.", e)
    }
    if (credential !is CustomCredential ||
        credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        throw GoogleSignInException("Jenis akun tidak didukung.")
    }
    return GoogleToken(GoogleIdTokenCredential.createFrom(credential.data).idToken, rawNonce)
}
