package com.hortusapp.hortuslogbook.constants

import android.content.Context
import androidx.annotation.StringRes
import com.hortusapp.hortuslogbook.R

/** Origine d'une graine (grainothèque, phase 10.7). */
enum class SeedOrigin(@param:StringRes private val labelRes: Int) : EnumWithLocalizedString {
    PURCHASED(R.string.seed_origin_purchased),
    HOME_SAVED(R.string.seed_origin_home_saved),
    EXCHANGED(R.string.seed_origin_exchanged);

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String = context.getString(labelRes)

    companion object {
        fun fromStorageKeyOrNull(key: String?): SeedOrigin? =
            key?.let { k -> entries.find { it.storageKey == k } }
    }
}
