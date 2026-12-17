package com.hortusapp.hortuslogbook.constants

import android.content.Context
import androidx.annotation.StringRes
import com.hortusapp.hortuslogbook.R

/**
 * Maladies et ravageurs courants du potager et du verger (phase 10.5).
 * OTHER permet une saisie libre (nom enregistré dans le problème).
 */
enum class PlantProblemType(
    val kind: Kind,
    @param:StringRes private val labelRes: Int
) : EnumWithLocalizedString {
    // Maladies
    DOWNY_MILDEW(Kind.DISEASE, R.string.problem_downy_mildew),
    POWDERY_MILDEW(Kind.DISEASE, R.string.problem_powdery_mildew),
    RUST(Kind.DISEASE, R.string.problem_rust),
    GREY_MOULD(Kind.DISEASE, R.string.problem_grey_mould),
    LEAF_CURL(Kind.DISEASE, R.string.problem_leaf_curl),
    SCAB(Kind.DISEASE, R.string.problem_scab),
    FUSARIUM_WILT(Kind.DISEASE, R.string.problem_fusarium_wilt),
    DAMPING_OFF(Kind.DISEASE, R.string.problem_damping_off),
    MONILIA(Kind.DISEASE, R.string.problem_monilia),
    BLOSSOM_END_ROT(Kind.DISEASE, R.string.problem_blossom_end_rot),

    // Ravageurs
    APHIDS(Kind.PEST, R.string.problem_aphids),
    SLUGS_SNAILS(Kind.PEST, R.string.problem_slugs_snails),
    CATERPILLARS(Kind.PEST, R.string.problem_caterpillars),
    FLEA_BEETLES(Kind.PEST, R.string.problem_flea_beetles),
    WHITEFLY(Kind.PEST, R.string.problem_whitefly),
    SPIDER_MITES(Kind.PEST, R.string.problem_spider_mites),
    COLORADO_BEETLE(Kind.PEST, R.string.problem_colorado_beetle),
    CARROT_FLY(Kind.PEST, R.string.problem_carrot_fly),
    LEEK_MOTH(Kind.PEST, R.string.problem_leek_moth),
    CODLING_MOTH(Kind.PEST, R.string.problem_codling_moth),
    VOLES(Kind.PEST, R.string.problem_voles),
    BIRDS(Kind.PEST, R.string.problem_birds),

    OTHER(Kind.OTHER, R.string.problem_other);

    enum class Kind(@param:StringRes val labelRes: Int) {
        DISEASE(R.string.problem_kind_disease),
        PEST(R.string.problem_kind_pest),
        OTHER(R.string.problem_kind_other)
    }

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String = context.getString(labelRes)

    companion object {
        /** Clé inconnue (sauvegarde d'une version plus récente) : traitée comme une saisie libre. */
        fun fromStorageKey(key: String): PlantProblemType = entries.find { it.storageKey == key } ?: OTHER
    }
}

/** Résultat du traitement d'un problème. */
enum class PlantProblemOutcome(@param:StringRes private val labelRes: Int) : EnumWithLocalizedString {
    ONGOING(R.string.problem_outcome_ongoing),
    IMPROVED(R.string.problem_outcome_improved),
    RESOLVED(R.string.problem_outcome_resolved),
    FAILED(R.string.problem_outcome_failed);

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String = context.getString(labelRes)

    companion object {
        fun fromStorageKey(key: String): PlantProblemOutcome = entries.find { it.storageKey == key } ?: ONGOING
    }
}
