package com.shakibmehrab.habitbuilder.backup

import android.app.Activity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.shakibmehrab.habitbuilder.App
import com.shakibmehrab.habitbuilder.BuildConfig

object GoogleSignIn {
    /** Debug builds pointed at `server/test/fake-server.js` use this client id and skip Google. */
    private const val PRETEND = "fake"

    suspend fun start(activity: Activity) {
        val backup = App.backup
        if (BuildConfig.DEBUG && BuildConfig.GOOGLE_CLIENT_ID == PRETEND) return backup.signIn("fake:tester", "tester@example.com")
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT_ID).build())
            .build()
        try {
            val found = CredentialManager.create(activity).getCredential(activity, request).credential
            if (found is CustomCredential && found.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(found.data)
                backup.signIn(google.idToken, google.id)
            } else backup.say("Google did not return an account. Try again.")
        } catch (_: GetCredentialCancellationException) {
            // The user closed the sheet.
        } catch (_: GetCredentialException) {
            backup.say("Google sign-in did not work. Check your connection and try again.")
        }
    }

    suspend fun forget(activity: Activity) = try {
        CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
    } catch (_: ClearCredentialException) {
        // Nothing was remembered.
    }
}
