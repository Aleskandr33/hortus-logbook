package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class PathTexture : EnumWithLocalizedString {
    CONCRETE,
    WOOD_CHIPS, 
    STRAW,
    STEPPING_STONES, 
    GRAVEL,
    MULCH;

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String {
        return context.getString(when (this) {
            CONCRETE -> R.string.texture_concrete
            WOOD_CHIPS -> R.string.texture_wood_chips
            STRAW -> R.string.texture_straw
            STEPPING_STONES -> R.string.texture_stepping_stones
            GRAVEL -> R.string.texture_gravel
            MULCH -> R.string.texture_mulch
        })
    }

    companion object {
        fun fromStorageKey(key: String): PathTexture {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid path texture: $key")
        }

        fun fromLocalizedString(value: String, context: Context): PathTexture {
            return entries.find { it.toLocalizedString(context) == value }
                ?: throw IllegalArgumentException("Invalid path texture string")
        }
    }
}