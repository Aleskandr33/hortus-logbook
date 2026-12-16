package com.hortusapp.hortuslogbook.constants

import android.content.Context
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import com.hortusapp.hortuslogbook.R

/**
 * Ce que l'on récolte. Portée par les récoltes et, depuis la version 25 de la base,
 * par les fiches graines et vivaces (« Ce que je récolte ») pour pré-remplir les récoltes.
 */
enum class HarvestCategory(
    @param:StringRes private val labelRes: Int,
    @param:StringRes val pluralLabelRes: Int,
    @param:ColorRes val colorRes: Int
) : EnumWithLocalizedString {
    VEGETABLE(R.string.category_vegetable, R.string.pdf_vegetables, R.color.harvest_vegetable_color),
    FRUIT(R.string.category_fruit, R.string.pdf_fruits, R.color.harvest_fruit_color),
    HERB(R.string.category_herb, R.string.pdf_herbs, R.color.harvest_herb_color),
    MEDICINAL(R.string.category_medicinal, R.string.pdf_medicinals, R.color.harvest_medicinal_color),
    FLOWER(R.string.category_flower, R.string.pdf_flowers, R.color.harvest_flower_color),
    MUSHROOM(R.string.category_mushroom, R.string.pdf_mushrooms, R.color.harvest_mushroom_color),
    OTHER(R.string.category_other, R.string.pdf_others, R.color.harvest_other_color);

    override val storageKey: String
        get() = name

    override fun toLocalizedString(context: Context): String = context.getString(labelRes)

    companion object {
        fun fromStorageKey(key: String): HarvestCategory {
            return entries.find { it.storageKey == key }
                ?: throw IllegalArgumentException("Invalid harvest category: $key")
        }

        fun fromStorageKeyOrNull(key: String?): HarvestCategory? =
            key?.let { k -> entries.find { it.storageKey == k } }

        fun fromLocalizedString(value: String, context: Context): HarvestCategory {
            return entries.find { it.toLocalizedString(context) == value }
                ?: throw IllegalArgumentException(
                    context.getString(R.string.error_invalid_category)
                )
        }

        /** Catégorie de récolte proposée pour une annuelle selon sa catégorie (null = pas de récolte). */
        fun suggestedForSeedCategory(productCategoryKey: String): HarvestCategory? = when (productCategoryKey) {
            ProductCategory.VEGETABLE.storageKey -> VEGETABLE
            ProductCategory.HERB.storageKey -> HERB
            ProductCategory.FLOWER.storageKey -> FLOWER
            else -> null
        }

        /** Catégorie de récolte proposée pour une vivace selon son type (null = à choisir). */
        fun suggestedForPlantType(plantTypeKey: String): HarvestCategory? = when (plantTypeKey) {
            PlantType.MUSHROOM.storageKey -> MUSHROOM
            else -> null
        }
    }
}
