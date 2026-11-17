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
import com.dg.precaldnp.analytics.PrecalAnalytics3250
import com.dg.precaldnp.util.PrefsTerms
import com.dg.precaldnp.util.PrefsPrintTemplate3250

class WelcomeActivity : ComponentActivity() {

    companion object {
        private const val SPLASH_MIN_DURATION_MS_3250 = 1400L
        // Allows Back from the optional A4 setup without a redirect loop.
        const val EXTRA_SKIP_PRINT_ONBOARDING3250 = "skip_print_onboarding_3250"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashStartMs3250 = SystemClock.elapsedRealtime()
        installSplashScreen().setKeepOnScreenCondition {
            SystemClock.elapsedRealtime() - splashStartMs3250 < SPLASH_MIN_DURATION_MS_3250
        }
        super.onCreate(savedInstanceState)
        // Same first-use A4 prerequisite as PrecalDemolens-jugoprex.
        // Preserve the existing terms, plans and capture navigation.
        if (savedInstanceState == null &&
            !intent.getBooleanExtra(EXTRA_SKIP_PRINT_ONBOARDING3250, false) &&
            PrefsPrintTemplate3250.shouldShowOnStartup(this)
        ) {
            startActivity(Intent(this, PrintTemplateActivity3250::class.java))
            finish()
            return
        }
        setContentView(R.layout.activity_welcome)
        PrecalAnalytics3250.track3250(this, "inicio_abierto", "inicio", "abierto")
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootWelcome))

        val tvTitle = findViewById<TextView>(R.id.tvTitle)
        val tvSub   = findViewById<TextView>(R.id.tvSub)
        val btnLeft = findViewById<Button>(R.id.btnLeft)
        val btnRight= findViewById<Button>(R.id.btnRight)
        val btnPlans3250 = findViewById<Button>(R.id.btnPlans3250)

        tvTitle.text = getString(R.string.welcome_title)
        tvSub.text   = getString(R.string.welcome_sub)

        // Etiquetas fijas: Ver instrucciones / Continuar
        btnLeft.text  = getString(R.string.welcome_view_instructions)
        btnRight.text = getString(R.string.common_continue)

        btnPlans3250.setOnClickListener {
            PrecalAnalytics3250.track3250(this, "inicio_planes_tocado", "inicio", "iniciado")
            startActivity(Intent(this, PlansActivity3250::class.java))
        }

        // Ver instrucciones (el usuario acepta ahí)
        btnLeft.setOnClickListener {
            PrecalAnalytics3250.track3250(this, "inicio_ayuda_tocada", "inicio", "iniciado")
            startActivity(Intent(this, InstructionsActivity::class.java))
        }

        // Continuar: sólo avanza si ya aceptó; si no, lo lleva a Instrucciones
        btnRight.setOnClickListener {
            if (PrefsTerms.isAccepted(this)) {
                PrecalAnalytics3250.track3250(this, "inicio_precal_tocado", "inicio", "iniciado")
                startActivity(Intent(this, StillCaptureActivity::class.java))
                finish()
            } else {
                PrecalAnalytics3250.track3250(this, "inicio_aceptacion_pendiente", "inicio", "bloqueado")
                // Sin cerrar Welcome, abrimos Instrucciones para que acepte
                startActivity(Intent(this, InstructionsActivity::class.java))
            }
        }
    }
}
