package com.hortusapp.hortuslogbook

import android.content.Context
import android.view.Menu
import android.view.View
import android.widget.PopupMenu
import com.hortusapp.hortuslogbook.constants.EnumWithLocalizedString

object MenuUtils {
    fun <T: EnumWithLocalizedString> createFilterMenu(
        context: Context,
        anchorView: View,
        items: List<T>,
        selectedItems: Set<T>,
        onSelectionChanged: (Set<T>) -> Unit
    ) {
        // Créer une copie mutable des items sélectionnés pour la manipulation locale
        val currentSelection = selectedItems.toMutableSet()

        val popup = PopupMenu(context, anchorView)
        items.forEachIndexed { index, item ->
            popup.menu.add(Menu.NONE, index, Menu.NONE, item.toLocalizedString(context)).apply {
                isCheckable = true
                isChecked = currentSelection.contains(item)
            }
        }

        // Activer la sélection multiple
        popup.menu.setGroupCheckable(Menu.NONE, true, false)

        popup.setOnMenuItemClickListener { menuItem ->
            val selectedItem = items[menuItem.itemId]

            // Mettre à jour la sélection locale
            if (menuItem.isChecked) {
                currentSelection.remove(selectedItem)
                menuItem.isChecked = false
            } else {
                currentSelection.add(selectedItem)
                menuItem.isChecked = true
            }

            // Notifier le changement avec une nouvelle copie de l'ensemble
            onSelectionChanged(currentSelection.toSet())
            true
        }

        popup.show()
    }
}