package com.dg.precaldnp.ui

import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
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
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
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

        val layout3250 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val padding3250 = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding3250, padding3250, padding3250, padding3250)
        }
        status3250 = TextView(this).apply {
            text = getString(R.string.account_signin_explanation)
            textSize = 18f
            gravity = Gravity.CENTER
        }
        signInButton3250 = Button(this).apply {
            setText(R.string.account_signin_button)
            setOnClickListener { signInWithGoogle3250() }
        }
        val cancelButton3250 = Button(this).apply {
            setText(R.string.common_cancel)
            setOnClickListener { finish() }
        }
        layout3250.addView(
            status3250,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        layout3250.addView(signInButton3250)
        layout3250.addView(cancelButton3250)
        setContentView(layout3250)
    }

    private fun signInWithGoogle3250() {
        val webClientId3250 = getString(R.string.default_web_client_id)
        if (!webClientId3250.endsWith(".apps.googleusercontent.com")) {
            status3250.setText(R.string.account_signin_not_configured)
            return
        }

        signInButton3250.isEnabled = false
        status3250.setText(R.string.account_signin_loading)
        val option3250 = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId3250)
            .setAutoSelectEnabled(false)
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
                    } catch (_: Exception) {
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
                        .addOnFailureListener {
                            showSignInError3250()
                        }
                }

                override fun onError(error3250: GetCredentialException) {
                    showSignInError3250()
                }
            }
        )
    }

    private fun showSignInError3250() {
        if (isFinishing || isDestroyed) return
        signInButton3250.isEnabled = true
        status3250.setText(R.string.account_signin_error)
    }
}
