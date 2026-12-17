package com.hortusapp.hortuslogbook

import android.content.Context
import android.content.Intent
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hortusapp.hortuslogbook.constants.SeedOrigin
import com.hortusapp.hortuslogbook.constants.SeedStockLevel

/**
 * Grainothèque (phase 10.7) : origine des graines et liste des graines à échanger.
 */
object SeedExchange {

    /** Graines proposées à l'échange, hors stock épuisé, triées par nom puis variété. */
    fun seedsToExchange(seeds: List<Seed>): List<Seed> =
        seeds.filter { it.forExchange && it.stockLevelKey != SeedStockLevel.EMPTY.storageKey }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.variety.orEmpty().lowercase() }))

    /** « Ma récolte 2025 », « Achetée », « Échange ou don 2024 »… ou null si rien n'est noté. */
    fun originLabel(context: Context, seed: Seed): String? {
        val origin = SeedOrigin.fromStorageKeyOrNull(seed.originKey)
        val label = origin?.toLocalizedString(context)
        return when {
            label != null && seed.seedYear != null -> "$label ${seed.seedYear}"
            else -> label
        }
    }

    /** Mention de la carte : origine, provenance et « À échanger ». */
    fun cardLabel(context: Context, seed: Seed): String? =
        listOfNotNull(
            originLabel(context, seed),
            seed.originSource?.takeIf { it.isNotBlank() },
            context.getString(R.string.seed_for_exchange_short).takeIf { seed.forExchange }
        ).takeIf { it.isNotEmpty() }?.joinToString(" · ")

    private fun line(context: Context, seed: Seed): String {
        val name = seed.variety?.takeIf { it.isNotBlank() }?.let { "${seed.name} ($it)" } ?: seed.name
        val details = listOfNotNull(
            originLabel(context, seed),
            SeedStockLevel.fromStorageKeyOrNull(seed.stockLevelKey)?.toLocalizedString(context)
        )
        return if (details.isEmpty()) "• $name" else "• $name — ${details.joinToString(", ")}"
    }

    fun showDialog(context: Context, seeds: List<Seed>) {
        val toExchange = seedsToExchange(seeds)
        val builder = MaterialAlertDialogBuilder(context).setTitle(R.string.seed_exchange_title)
        if (toExchange.isEmpty()) {
            builder.setMessage(R.string.seed_exchange_empty)
                .setPositiveButton(R.string.close, null)
                .show()
            return
        }
        val lines = toExchange.joinToString("\n") { line(context, it) }
        builder.setMessage(lines)
            .setPositiveButton(R.string.seed_renewal_share) { _, _ ->
                val title = context.getString(R.string.seed_exchange_title)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_TEXT, "$title\n\n$lines")
                }
                context.startActivity(Intent.createChooser(send, context.getString(R.string.seed_renewal_share)))
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }
}
