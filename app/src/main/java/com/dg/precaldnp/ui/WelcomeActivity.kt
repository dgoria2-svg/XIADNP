// app/src/main/java/com/dg/precaldnp/ui/WelcomeActivity.kt
package com.dg.precaldnp.ui

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.widget.Button
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.dg.precaldnp.R
import com.dg.precaldnp.util.PrefsTerms

class WelcomeActivity : ComponentActivity() {

    companion object {
        private const val SPLASH_MIN_DURATION_MS_3250 = 1400L

        // Presente cuando se vuelve a Welcome desde otra pantalla de la app: evita que se
        // dispare de nuevo el splash del sistema (con su propia animación de salida), que
        // compite con la transición de "volver" y tapa el slide con un flash del fondo del splash.
        const val EXTRA_SKIP_SPLASH = "skip_splash"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (intent.getBooleanExtra(EXTRA_SKIP_SPLASH, false)) {
            setTheme(R.style.Theme_MedirDNP)
        } else {
            val splashStartMs3250 = SystemClock.elapsedRealtime()
            installSplashScreen().setKeepOnScreenCondition {
                SystemClock.elapsedRealtime() - splashStartMs3250 < SPLASH_MIN_DURATION_MS_3250
            }
        }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_welcome)
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootWelcome))

        val tvTitle = findViewById<TextView>(R.id.tvTitle)
        val tvSub   = findViewById<TextView>(R.id.tvSub)
        val btnLeft = findViewById<Button>(R.id.btnLeft)
        val btnRight= findViewById<Button>(R.id.btnRight)

        tvTitle.text = getString(R.string.welcome_title)
        tvSub.text   = getString(R.string.welcome_sub)

        // Etiquetas fijas: Ver instrucciones / Continuar
        btnLeft.text  = getString(R.string.welcome_view_instructions)
        btnRight.text = getString(R.string.common_continue)

        // Ver instrucciones (el usuario acepta ahí)
        btnLeft.setOnClickListener {
            startActivity(Intent(this, InstructionsActivity::class.java))
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
        }

        // Continuar: sólo avanza si ya aceptó; si no, lo lleva a Instrucciones
        btnRight.setOnClickListener {
            if (PrefsTerms.isAccepted(this)) {
                startActivity(Intent(this, StillCaptureActivity::class.java))
                finish()
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
            } else {
                // Sin cerrar Welcome, abrimos Instrucciones para que acepte
                startActivity(Intent(this, InstructionsActivity::class.java))
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
            }
        }
    }
}
