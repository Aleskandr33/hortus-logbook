package com.hortusapp.hortuslogbook.constants

import android.content.Context
import com.hortusapp.hortuslogbook.R

enum class PlotShape(val storageKey: String) {
    RECTANGLE("RECTANGLE"),
    CIRCLE("CIRCLE"),
    TRIANGLE("TRIANGLE");

    fun toLocalizedString(context: Context): String {
        return when (this) {
            RECTANGLE -> context.getString(R.string.plot_shape_rectangle)
            CIRCLE -> context.getString(R.string.plot_shape_circle)
            TRIANGLE -> context.getString(R.string.plot_shape_triangle)
        }
    }

    companion object {
        fun fromStorageKey(key: String): PlotShape {
            return entries.find { it.storageKey == key } ?: RECTANGLE
        }
    }
}