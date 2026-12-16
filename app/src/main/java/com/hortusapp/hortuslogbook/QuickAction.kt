package com.hortusapp.hortuslogbook

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.Fragment

/**
 * Actions rapides lancées depuis les raccourcis de l'icône (res/xml/shortcuts.xml).
 *
 * MainActivity ouvre l'écran voulu en lui passant l'action en argument ;
 * le fragment ouvre ensuite le formulaire correspondant, une seule fois.
 */
enum class QuickAction(val intentAction: String) {
    NEW_ACTIVITY("com.hortusapp.hortuslogbook.action.NEW_ACTIVITY"),
    NEW_SEED("com.hortusapp.hortuslogbook.action.NEW_SEED"),
    NEW_NOTE("com.hortusapp.hortuslogbook.action.NEW_NOTE");

    fun toArguments(): Bundle = Bundle().apply { putString(ARG_QUICK_ACTION, name) }

    companion object {
        private const val ARG_QUICK_ACTION = "quick_action"

        fun fromIntent(intent: Intent?): QuickAction? =
            entries.firstOrNull { it.intentAction == intent?.action }

        /** Lit et retire l'action des arguments du fragment (pour ne pas la rejouer). */
        fun consume(fragment: Fragment): QuickAction? {
            val args = fragment.arguments ?: return null
            val name = args.getString(ARG_QUICK_ACTION) ?: return null
            args.remove(ARG_QUICK_ACTION)
            return entries.firstOrNull { it.name == name }
        }
    }
}
