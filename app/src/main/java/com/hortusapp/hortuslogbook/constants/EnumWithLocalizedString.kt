package com.hortusapp.hortuslogbook.constants

import android.content.Context

interface EnumWithLocalizedString {
    val storageKey: String
    fun toLocalizedString(context: Context): String
}