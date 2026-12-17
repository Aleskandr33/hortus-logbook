package com.hortusapp.hortuslogbook

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Partage du bilan de saison sous forme d'image (phase 10.8).
 */
object SeasonReviewShare {

    private const val TAG = "SeasonReviewShare"
    private const val SHARE_DIR = "share"

    /** Dessine [card] dans une image PNG, puis ouvre le menu de partage d'Android. */
    fun shareCard(context: Context, scope: CoroutineScope, card: View, year: Int) {
        if (card.width == 0 || card.height == 0) return
        // Fond de la surface sous la carte, pour que les coins arrondis ne soient pas transparents
        val background = MaterialColors.getColor(card, com.google.android.material.R.attr.colorSurface)
        val bitmap = createBitmap(card.width, card.height).also { bmp ->
            Canvas(bmp).apply {
                drawColor(background)
                card.draw(this)
            }
        }

        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.getExternalFilesDir(null), SHARE_DIR).apply { mkdirs() }
                    File(dir, "season_review_$year.png").also { file ->
                        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
                bitmap.recycle()
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                val title = context.getString(R.string.season_review_headline, year)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    clipData = ClipData.newRawUri(title, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, context.getString(R.string.season_review_share)))
            } catch (e: Exception) {
                Log.e(TAG, "Could not share the season review", e)
                Toast.makeText(context, R.string.season_review_share_error, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
