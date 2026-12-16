package com.hortusapp.hortuslogbook

import android.content.Context
import android.content.Intent
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hortusapp.hortuslogbook.SeedViability.RenewalReason

/**
 * Graines à renouveler : libellés du badge et liste partageable (phase 10.1).
 */
object SeedRenewal {

    fun label(context: Context, reason: RenewalReason): String = context.getString(
        when (reason) {
            RenewalReason.EMPTY -> R.string.seed_renewal_badge_empty
            RenewalReason.LOW -> R.string.seed_renewal_badge_low
            RenewalReason.TOO_OLD -> R.string.seed_renewal_badge_too_old
        }
    )

    /** Graines à renouveler, triées par urgence (épuisées, trop vieilles, stock bas) puis par nom. */
    fun seedsToRenew(seeds: List<Seed>, currentYear: Int): List<Pair<Seed, RenewalReason>> =
        seeds.mapNotNull { seed -> SeedViability.renewalReason(seed, currentYear)?.let { seed to it } }
            .sortedWith(compareBy({ it.second.ordinal }, { it.first.name.lowercase() }))

    private fun displayName(seed: Seed): String =
        seed.variety?.takeIf { it.isNotBlank() }?.let { "${seed.name} ($it)" } ?: seed.name

    fun showDialog(context: Context, seeds: List<Seed>) {
        val toRenew = seedsToRenew(seeds, java.time.Year.now().value)
        val builder = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.seed_renewal_title)

        if (toRenew.isEmpty()) {
            builder.setMessage(R.string.seed_renewal_empty)
                .setPositiveButton(R.string.close, null)
                .show()
            return
        }

        val lines = toRenew.map { (seed, reason) -> "• ${displayName(seed)} — ${label(context, reason)}" }
        builder.setMessage(lines.joinToString("\n"))
            .setPositiveButton(R.string.seed_renewal_share) { _, _ ->
                val text = context.getString(R.string.seed_renewal_title) + "\n\n" + lines.joinToString("\n")
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.seed_renewal_title))
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(send, context.getString(R.string.seed_renewal_share)))
            }
            .setNegativeButton(R.string.close, null)
            .show()
    }
}
