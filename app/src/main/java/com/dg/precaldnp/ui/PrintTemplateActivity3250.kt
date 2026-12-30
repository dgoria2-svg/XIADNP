package com.dg.precaldnp.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Button
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.content.FileProvider
import com.dg.precaldnp.R
import com.dg.precaldnp.analytics.PrecalAnalytics3250
import com.dg.precaldnp.util.PrefsPrintTemplate3250
import java.io.File
import java.io.FileOutputStream

/**
 * Paso físico antes de las instrucciones: imprimir la plantilla real A4.
 * No supone que abrir el diálogo de impresión equivale a haber impreso.
 */
class PrintTemplateActivity3250 : ComponentActivity() {
    companion object {
        private const val PDF_FILE_NAME_3250 = "pdf_captura_precal_A4.pdf"
        private const val PDF_MIME_3250 = "application/pdf"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_print_template_3250)
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootPrintTemplate3250))

        if (savedInstanceState == null) {
            // Primera presentación en esta instancia, no impresión ni aceptación.
            PrecalAnalytics3250.track3250(this, "plantilla_inicio_vista", "inicio", "abierto")
        }

        findViewById<Button>(R.id.btnPrintTemplate3250).setOnClickListener {
            printTemplate3250()
        }
        findViewById<Button>(R.id.btnShareTemplate3250).setOnClickListener {
            shareTemplate3250()
        }
        findViewById<Button>(R.id.btnTemplateReady3250).setOnClickListener {
            // Autodeclaración, no verificación de una impresión física.
            PrefsPrintTemplate3250.markUserHasTemplate3250(this)
            PrecalAnalytics3250.track3250(this, "plantilla_lista_indicada", "inicio", "ok")
            showInstructions3250()
        }
        onBackPressedDispatcher.addCallback(this) {
            startActivity(Intent(this@PrintTemplateActivity3250, WelcomeActivity::class.java).apply {
                putExtra(WelcomeActivity.EXTRA_SKIP_PRINT_ONBOARDING3250, true)
            })
            finish()
        }
    }

    private fun showInstructions3250() {
        startActivity(Intent(this, InstructionsActivity::class.java))
        finish()
    }

    private fun printTemplate3250() {
        try {
            val manager3250 = getSystemService(Context.PRINT_SERVICE) as PrintManager
            val attributes3250 = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                .build()

            manager3250.print(
                PDF_FILE_NAME_3250,
                object : PrintDocumentAdapter() {
                    override fun onLayout(
                        oldAttributes: PrintAttributes,
                        newAttributes: PrintAttributes,
                        cancellationSignal: CancellationSignal,
                        callback: LayoutResultCallback,
                        extras: Bundle?
                    ) {
                        if (cancellationSignal.isCanceled) {
                            callback.onLayoutCancelled()
                            return
                        }
                        val info3250 = PrintDocumentInfo.Builder(PDF_FILE_NAME_3250)
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(1)
                            .build()
                        callback.onLayoutFinished(info3250, true)
                    }

                    override fun onWrite(
                        pages: Array<out PageRange>,
                        destination: ParcelFileDescriptor,
                        cancellationSignal: CancellationSignal,
                        callback: WriteResultCallback
                    ) {
                        if (cancellationSignal.isCanceled) {
                            callback.onWriteCancelled()
                            return
                        }
                        try {
                            resources.openRawResource(R.raw.precal_demolens_a4_100mm).use { source3250 ->
                                FileOutputStream(destination.fileDescriptor).use { target3250 ->
                                    source3250.copyTo(target3250)
                                    target3250.flush()
                                }
                            }
                            if (cancellationSignal.isCanceled) {
                                callback.onWriteCancelled()
                            } else {
                                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                            }
                        } catch (e: Exception) {
                            callback.onWriteFailed(getString(R.string.print_first_prepare_error))
                        }
                    }
                },
                attributes3250
            )
            // Se abrió la interfaz de impresión; no se confirma aquí que imprimió.
            PrecalAnalytics3250.track3250(this, "plantilla_impresion_solicitada", "inicio", "iniciado")
        } catch (_: Exception) {
            Toast.makeText(this, R.string.print_first_print_error, Toast.LENGTH_LONG).show()
        }
    }

    private fun shareTemplate3250() {
        val uri3250 = try {
            val outFile3250 = File(cacheDir, PDF_FILE_NAME_3250)
            resources.openRawResource(R.raw.precal_demolens_a4_100mm).use { source3250 ->
                FileOutputStream(outFile3250).use { target3250 ->
                    source3250.copyTo(target3250)
                }
            }
            FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                outFile3250
            )
        } catch (_: Exception) {
            Toast.makeText(this, R.string.print_first_prepare_error, Toast.LENGTH_LONG).show()
            return
        }

        val grant3250 = ClipData.newUri(contentResolver, "Precal A4", uri3250)
        val intent3250 = Intent(Intent.ACTION_SEND).apply {
            type = PDF_MIME_3250
            putExtra(Intent.EXTRA_STREAM, uri3250)
            clipData = grant3250
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser3250 = Intent.createChooser(intent3250, getString(R.string.print_first_share)).apply {
            // Honor / Android Sharesheet necesita acceso también para la vista previa.
            clipData = grant3250
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(chooser3250)
            PrecalAnalytics3250.track3250(this, "plantilla_compartir_abierto", "inicio", "abierto")
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.print_first_share_error, Toast.LENGTH_LONG).show()
        }
    }
}
