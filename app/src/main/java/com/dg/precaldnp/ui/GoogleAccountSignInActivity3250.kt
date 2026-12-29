package com.dg.precaldnp.ui

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialException
import com.dg.precaldnp.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider

class GoogleAccountSignInActivity3250 : ComponentActivity() {
    private lateinit var status3250: TextView
    private lateinit var signInButton3250: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseAuth.getInstance().currentUser != null) {
            setResult(RESULT_OK)
            finish()
            return
        }

        setContentView(R.layout.activity_google_account_sign_in_3250)
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootGoogleSignIn3250))
        status3250 = findViewById(R.id.tvGoogleSignInStatus3250)
        signInButton3250 = findViewById(R.id.btnGoogleSignIn3250)
        signInButton3250.setOnClickListener { signInWithGoogle3250() }
        findViewById<Button>(R.id.btnGoogleSignInBack3250).setOnClickListener { finish() }
    }

    private fun signInWithGoogle3250() {
        val webClientId3250 = getString(R.string.default_web_client_id)
        if (!webClientId3250.endsWith(".apps.googleusercontent.com")) {
            showStatus3250(R.string.account_signin_not_configured)
            return
        }

        signInButton3250.isEnabled = false
        showStatus3250(R.string.account_signin_loading)
        val option3250 = GetSignInWithGoogleOption.Builder(webClientId3250)
            .build()
        val request3250 = GetCredentialRequest.Builder()
            .addCredentialOption(option3250)
            .build()

        CredentialManager.create(this).getCredentialAsync(
            this,
            request3250,
            null,
            ContextCompat.getMainExecutor(this),
            object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                override fun onResult(result3250: GetCredentialResponse) {
                    val credential3250 = result3250.credential
                    if (credential3250 !is CustomCredential ||
                        credential3250.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                    ) {
                        showSignInError3250()
                        return
                    }

                    val googleCredential3250 = try {
                        GoogleIdTokenCredential.createFrom(credential3250.data)
                    } catch (error3250: Exception) {
                        Log.w("PrecalGoogleSignIn", "Token parsing failed: ${error3250.javaClass.simpleName}")
                        showSignInError3250()
                        return
                    }
                    val firebaseCredential3250 = GoogleAuthProvider.getCredential(
                        googleCredential3250.idToken,
                        null
                    )
                    FirebaseAuth.getInstance()
                        .signInWithCredential(firebaseCredential3250)
                        .addOnSuccessListener {
                            setResult(RESULT_OK)
                            finish()
                        }
                        .addOnFailureListener { error3250 ->
                            Log.w("PrecalGoogleSignIn", "Firebase sign-in failed: ${error3250.javaClass.simpleName}, code=${(error3250 as? com.google.firebase.auth.FirebaseAuthException)?.errorCode}")
                            showSignInError3250()
                        }
                }

                override fun onError(error3250: GetCredentialException) {
                    Log.w("PrecalGoogleSignIn", "Credential Manager failed: ${error3250.javaClass.simpleName}, type=${error3250.type}")
                    showSignInError3250()
                }
            }
        )
    }

    private fun showStatus3250(message3250: Int) {
        status3250.setText(message3250)
        status3250.visibility = View.VISIBLE
    }

    private fun showSignInError3250() {
        if (isFinishing || isDestroyed) return
        signInButton3250.isEnabled = true
        showStatus3250(R.string.account_signin_error)
    }
}
