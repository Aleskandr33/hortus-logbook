package com.hortusapp.hortuslogbook

import android.content.Context
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import com.google.mlkit.vision.text.Text
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Service injectable (Hilt) qui orchestre la reconnaissance OCR d'un sachet de graines
 * via Google ML Kit Text Recognition v2 (on-device, multilingue).
 */
@Singleton
class SeedPacketRecognizer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val parser: SeedPacketParser
) {
    /**
     * Analyse une image depuis son chemin local et retourne le résultat OCR parsé.
     * Utilise suspendCancellableCoroutine pour convertir le callback ML Kit en coroutine,
     * ce qui évite le deadlock de Tasks.await() sur les threads IO.
     */
    suspend fun recognizeFromImagePath(imagePath: String): OcrScanResult {
        // Décodage du bitmap sur IO
        val bitmap = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(imagePath)
        } ?: return OcrScanResult.Error(
            IllegalArgumentException("Impossible de décoder l'image : $imagePath")
        )

        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            // Conversion du callback ML Kit en coroutine suspend sans bloquer de thread
            val visionText: Text = suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { result -> cont.resume(result) }
                    .addOnFailureListener { e -> cont.resumeWithException(e) }
                cont.invokeOnCancellation { recognizer.close() }
            }

            bitmap.recycle()

            if (visionText.text.isBlank()) {
                OcrScanResult.NoTextFound("Aucun texte détecté sur cette image")
            } else {
                parser.parse(visionText.text)
            }
        } catch (e: Exception) {
            bitmap.recycle()
            OcrScanResult.Error(e)
        }
    }
}
