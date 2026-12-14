package com.hortusapp.hortuslogbook

import android.content.Context
import com.hortusapp.hortuslogbook.R.*
import com.hortusapp.hortuslogbook.constants.HarvestCategory
import com.hortusapp.hortuslogbook.constants.PeriodType
import com.hortusapp.hortuslogbook.constants.PlantType
import com.hortusapp.hortuslogbook.constants.ProductCategory
import com.itextpdf.text.Rectangle
import com.itextpdf.text.BaseColor
import com.itextpdf.text.Document
import com.itextpdf.text.Paragraph
import com.itextpdf.text.Phrase
import com.itextpdf.text.pdf.PdfPCell
import com.itextpdf.text.pdf.PdfPTable
import com.itextpdf.text.pdf.PdfWriter
import com.itextpdf.text.Image
import com.itextpdf.text.Element
import java.io.FileOutputStream
import java.util.Locale

class PdfGenerator(private val context: Context) {

    fun generateSeedingCalendar(seeds: List<Seed>, filePath: String) {
        Document().apply {
            PdfWriter.getInstance(this, FileOutputStream(filePath))
            open()

            val logo = Image.getInstance(context.resources.openRawResource(R.raw.logo).readBytes())
            logo.scaleToFit(120f, 120f)
            logo.alignment = Element.ALIGN_CENTER
            add(logo)

            val table = PdfPTable(13).apply {
                widthPercentage = 100f
                setWidths(floatArrayOf(30f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f))
            }

            // En-tête
            table.addCell(context.getString(string.pdf_annual_plants))
            for (i in 1..12) table.addCell(i.toString())

            // Catégories
            mapOf(
                context.getString(string.pdf_vegetables) to seeds.filter { it.categoryKey == ProductCategory.VEGETABLE.storageKey },
                context.getString(string.pdf_flowers) to seeds.filter { it.categoryKey == ProductCategory.FLOWER.storageKey },
                context.getString(string.pdf_herbs) to seeds.filter { it.categoryKey == ProductCategory.HERB.storageKey },
                context.getString(string.pdf_green_manure) to seeds.filter { it.categoryKey == ProductCategory.GREEN_MANURE.storageKey }
            ).forEach { (category, seedList) ->
                val categoryCell = PdfPCell(Phrase(category)).apply {
                    backgroundColor = BaseColor(230,230,230)
                    colspan = 13
                }
                table.addCell(categoryCell)

                seedList.forEach { seed ->
                    val nameWithVariety = if (seed.variety.isNullOrBlank()) {
                        seed.name
                    } else {
                        "${seed.name} (${seed.variety})"
                    }
                    table.addCell(nameWithVariety)

                    for (month in 1..12) {
                        val periodsInMonth = seed.periods.filter { isMonthInPeriod(month, it) }
                        table.addCell(createDividedCell(periodsInMonth))
                    }
                }
            }

            // Légende mise à jour avec la plantation
            val legend = PdfPTable(4)
            listOf(
                context.getString(string.pdf_sowing) to BaseColor(112, 160, 208),
                context.getString(string.pdf_planting) to BaseColor(221, 172, 81),
                context.getString(string.pdf_flowering) to BaseColor(228, 139, 169),
                context.getString(string.pdf_harvesting) to BaseColor(168, 198, 169)
            ).forEach { (text, color) ->
                PdfPCell(Phrase(text)).apply {
                    backgroundColor = color
                    legend.addCell(this)
                }
            }

            add(legend)
            add(table)
            close()
        }
    }

    fun generatePerennialCalendar(perennials: List<Perennial>, filePath: String) {
        Document().apply {
            PdfWriter.getInstance(this, FileOutputStream(filePath))
            open()

            val logo = Image.getInstance(context.resources.openRawResource(R.raw.logo).readBytes())
            logo.scaleToFit(120f, 120f)
            logo.alignment = Element.ALIGN_CENTER
            add(logo)

            val table = PdfPTable(13).apply {
                widthPercentage = 100f
                setWidths(floatArrayOf(30f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f, 5.8f))
            }

            // En-tête
            table.addCell(context.getString(string.pdf_perennials))
            for (i in 1..12) table.addCell(i.toString())

            // Catégories
            mapOf(
                context.getString(string.pdf_trees) to perennials.filter { it.typeKey == PlantType.TREE.storageKey },
                context.getString(string.pdf_shrubs) to perennials.filter { it.typeKey == PlantType.SHRUB.storageKey },
                context.getString(string.pdf_small_shrubs) to perennials.filter { it.typeKey == PlantType.BUSH.storageKey },
                context.getString(string.pdf_climbing) to perennials.filter { it.typeKey == PlantType.CLIMBING.storageKey },
                context.getString(string.pdf_ground_cover) to perennials.filter { it.typeKey == PlantType.GROUND_COVER.storageKey },
                context.getString(string.pdf_others) to perennials.filter { it.typeKey == PlantType.OTHER.storageKey }
            ).forEach { (category, perennialList) ->
                val categoryCell = PdfPCell(Phrase(category)).apply {
                    backgroundColor = BaseColor(230,230,230)
                    colspan = 13
                }
                table.addCell(categoryCell)

                perennialList.forEach { perennial ->
                    // Modification ici : Ajout du nom et de la variété
                    val nameWithVariety = if (perennial.variety.isNullOrBlank()) {
                        perennial.name
                    } else {
                        "${perennial.name} (${perennial.variety})"
                    }
                    table.addCell(nameWithVariety)

                    for (month in 1..12) {
                        val periodsInMonth = perennial.periods.filter { isMonthInPeriod(month, it) }
                        table.addCell(createDividedCell(periodsInMonth))
                    }
                }
            }

            // Légende
            val legend = PdfPTable(4)
            listOf(
                context.getString(string.pdf_pruning) to BaseColor(215, 197, 171),
                context.getString(string.pdf_flowering) to BaseColor(228, 139, 169),
                context.getString(string.pdf_harvesting) to BaseColor(168, 198, 169),
                context.getString(string.pdf_multiplication) to BaseColor(177, 148, 182)
            ).forEach { (text, color) ->
                PdfPCell(Phrase(text)).apply {
                    backgroundColor = color
                    legend.addCell(this)
                }
            }

            add(legend)
            add(table)
            close()
        }
    }

    private fun createDividedCell(periods: List<Any>): PdfPCell {
        val cell = PdfPCell()
        if (periods.isEmpty()) {
            cell.border = Rectangle.BOX
            return cell
        }

        val innerTable = PdfPTable(1).apply {
            widthPercentage = 100f
            totalWidth = 100f
        }

        val heightPerPeriod = 20f / periods.size // Hauteur fixe divisée par le nombre de périodes

        periods.forEach { period ->
            val subCell = PdfPCell().apply {
                fixedHeight = heightPerPeriod
                border = Rectangle.NO_BORDER
                paddingTop = 0f
                paddingBottom = 0f
                backgroundColor = when (period) {
                    is SeedPeriod -> when(period.type) {
                        PeriodType.SOWING -> BaseColor(112, 160, 208)
                        PeriodType.PLANTING -> BaseColor(221, 172, 81)
                        PeriodType.FLOWERING -> BaseColor(228, 139, 169)
                        PeriodType.HARVEST -> BaseColor(168, 198, 169)
                        else -> BaseColor.WHITE
                    }
                    is PerennialPeriod -> when(period.type) {
                        PeriodType.PRUNING -> BaseColor(215, 197, 171)
                        PeriodType.FLOWERING -> BaseColor(228, 139, 169)
                        PeriodType.HARVEST -> BaseColor(168, 198, 169)
                        PeriodType.MULTIPLICATION -> BaseColor(177, 148, 182)
                        else -> BaseColor.WHITE
                    }
                    else -> BaseColor.WHITE
                }
            }
            innerTable.addCell(subCell)
        }

        cell.addElement(innerTable)
        cell.border = Rectangle.BOX
        return cell
    }

    private fun isMonthInPeriod(month: Int, period: Any, startOrEnd: String = "both"): Boolean {
        val (startDate, endDate) = when (period) {
            is SeedPeriod -> period.startDate to period.endDate
            is PerennialPeriod -> period.startDate to period.endDate
            else -> throw IllegalArgumentException("Type de période non supporté")
        }

        return when (startOrEnd) {
            "start" -> when {
                month < startDate.monthValue -> false
                month > startDate.monthValue -> true
                else -> startDate.dayOfMonth <= 15
            }
            "end" -> when {
                month < endDate.monthValue -> true
                month > endDate.monthValue -> false
                else -> endDate.dayOfMonth > 15
            }
            else -> month in startDate.monthValue..endDate.monthValue
        }
    }

    fun generateHarvestingCalendar(harvests: List<HarvestSummary>, filePath: String, year: Int) {
        val fontTitle = com.itextpdf.text.Font(
            com.itextpdf.text.Font.FontFamily.HELVETICA, 18f, com.itextpdf.text.Font.BOLD
        )
        val fontSubtitle = com.itextpdf.text.Font(
            com.itextpdf.text.Font.FontFamily.HELVETICA, 12f, com.itextpdf.text.Font.NORMAL,
            BaseColor(100, 100, 100)
        )
        val fontCategoryHeader = com.itextpdf.text.Font(
            com.itextpdf.text.Font.FontFamily.HELVETICA, 12f, com.itextpdf.text.Font.BOLD,
            BaseColor.WHITE
        )
        val fontTableHeader = com.itextpdf.text.Font(
            com.itextpdf.text.Font.FontFamily.HELVETICA, 10f, com.itextpdf.text.Font.BOLD
        )
        val fontNormal = com.itextpdf.text.Font(
            com.itextpdf.text.Font.FontFamily.HELVETICA, 10f, com.itextpdf.text.Font.NORMAL
        )
        val fontBold = com.itextpdf.text.Font(
            com.itextpdf.text.Font.FontFamily.HELVETICA, 10f, com.itextpdf.text.Font.BOLD
        )
        val fontGrandTotal = com.itextpdf.text.Font(
            com.itextpdf.text.Font.FontFamily.HELVETICA, 13f, com.itextpdf.text.Font.BOLD
        )
        val fontFooter = com.itextpdf.text.Font(
            com.itextpdf.text.Font.FontFamily.HELVETICA, 8f, com.itextpdf.text.Font.ITALIC,
            BaseColor(150, 150, 150)
        )

        // Couleurs par catégorie
        val categoryColors = mapOf(
            HarvestCategory.VEGETABLE to BaseColor(76, 175, 80),   // #4CAF50
            HarvestCategory.FRUIT to BaseColor(255, 152, 0),       // #FF9800
            HarvestCategory.HERB to BaseColor(156, 39, 176),       // #9C27B0
            HarvestCategory.OTHER to BaseColor(96, 125, 139)       // #607D8B
        )

        Document().apply {
            PdfWriter.getInstance(this, FileOutputStream(filePath))
            open()

            // Logo
            val logo = Image.getInstance(context.resources.openRawResource(R.raw.logo).readBytes())
            logo.scaleToFit(80f, 80f)
            logo.alignment = Element.ALIGN_CENTER
            add(logo)

            // Titre
            val title = Paragraph(context.getString(string.pdf_harvests_title, year), fontTitle).apply {
                alignment = Element.ALIGN_CENTER
                spacingAfter = 4f
            }
            add(title)

            // Résumé global
            val grandTotal = harvests.sumOf { it.total.toDouble() }.toFloat()
            val totalCount = harvests.sumOf { it.harvestCount }
            val topPlant = harvests.maxByOrNull { it.total }

            val summaryLines = mutableListOf<String>()
            summaryLines.add("${context.getString(string.harvest_grand_total)} : ${String.format(Locale.getDefault(), "%.1f kg", grandTotal)}")
            summaryLines.add("${context.getString(string.harvest_dashboard_count)} : $totalCount")
            if (topPlant != null) {
                summaryLines.add("${context.getString(string.harvest_dashboard_top)} : ${topPlant.name} (${String.format(Locale.getDefault(), "%.1f kg", topPlant.total)})")
            }

            val summary = Paragraph(summaryLines.joinToString("  •  "), fontSubtitle).apply {
                alignment = Element.ALIGN_CENTER
                spacingAfter = 16f
            }
            add(summary)

            // Catégories ordonnées
            val categories = listOf(
                HarvestCategory.VEGETABLE to context.getString(string.pdf_vegetables),
                HarvestCategory.FRUIT to context.getString(string.pdf_fruits),
                HarvestCategory.HERB to context.getString(string.pdf_herbs),
                HarvestCategory.OTHER to context.getString(string.pdf_others)
            )

            for ((category, categoryName) in categories) {
                val categoryHarvests = harvests
                    .filter { it.categoryKey == category.storageKey }
                    .sortedByDescending { it.total }

                if (categoryHarvests.isEmpty()) continue

                val bgColor = categoryColors[category] ?: BaseColor.GRAY

                // Table pour cette catégorie
                val table = PdfPTable(3).apply {
                    widthPercentage = 100f
                    setWidths(floatArrayOf(55f, 20f, 25f))
                    spacingBefore = 8f
                }

                // En-tête catégorie (pleine largeur, coloré)
                val categoryCell = PdfPCell(Phrase(categoryName, fontCategoryHeader)).apply {
                    backgroundColor = bgColor
                    colspan = 3
                    paddingTop = 6f
                    paddingBottom = 6f
                    paddingLeft = 8f
                    borderColor = bgColor
                }
                table.addCell(categoryCell)

                // En-tête colonnes
                val headerBg = BaseColor(240, 240, 240)
                listOf(
                    context.getString(string.pdf_plant),
                    context.getString(string.harvest_dashboard_count),
                    context.getString(string.pdf_total_quantity)
                ).forEach { label ->
                    val cell = PdfPCell(Phrase(label, fontTableHeader)).apply {
                        backgroundColor = headerBg
                        paddingTop = 4f
                        paddingBottom = 4f
                        paddingLeft = 6f
                        borderColor = BaseColor(220, 220, 220)
                    }
                    table.addCell(cell)
                }

                // Lignes de données (alternance de couleur)
                var isAlt = false
                var subtotal = 0f
                for (harvest in categoryHarvests) {
                    val rowBg = if (isAlt) BaseColor(248, 248, 248) else BaseColor.WHITE

                    val nameCell = PdfPCell(Phrase(harvest.name, fontNormal)).apply {
                        backgroundColor = rowBg
                        paddingTop = 3f
                        paddingBottom = 3f
                        paddingLeft = 6f
                        borderColor = BaseColor(230, 230, 230)
                    }
                    table.addCell(nameCell)

                    val countCell = PdfPCell(Phrase(harvest.harvestCount.toString(), fontNormal)).apply {
                        backgroundColor = rowBg
                        horizontalAlignment = Element.ALIGN_CENTER
                        paddingTop = 3f
                        paddingBottom = 3f
                        borderColor = BaseColor(230, 230, 230)
                    }
                    table.addCell(countCell)

                    val totalCell = PdfPCell(Phrase(
                        String.format(Locale.getDefault(), "%.1f kg", harvest.total), fontNormal
                    )).apply {
                        backgroundColor = rowBg
                        horizontalAlignment = Element.ALIGN_RIGHT
                        paddingTop = 3f
                        paddingBottom = 3f
                        paddingRight = 6f
                        borderColor = BaseColor(230, 230, 230)
                    }
                    table.addCell(totalCell)

                    subtotal += harvest.total
                    isAlt = !isAlt
                }

                // Sous-total
                val subtotalLabelCell = PdfPCell(Phrase(
                    context.getString(string.harvest_subtotal), fontBold
                )).apply {
                    colspan = 2
                    backgroundColor = BaseColor(245, 245, 245)
                    paddingTop = 4f
                    paddingBottom = 4f
                    paddingLeft = 6f
                    borderColor = BaseColor(200, 200, 200)
                }
                table.addCell(subtotalLabelCell)

                val subtotalValueCell = PdfPCell(Phrase(
                    String.format(Locale.getDefault(), "%.1f kg", subtotal), fontBold
                )).apply {
                    backgroundColor = BaseColor(245, 245, 245)
                    horizontalAlignment = Element.ALIGN_RIGHT
                    paddingTop = 4f
                    paddingBottom = 4f
                    paddingRight = 6f
                    borderColor = BaseColor(200, 200, 200)
                }
                table.addCell(subtotalValueCell)

                add(table)
            }

            // Total général
            val grandTotalParagraph = Paragraph(
                "${context.getString(string.harvest_grand_total)} : ${String.format(Locale.getDefault(), "%.1f kg", grandTotal)}",
                fontGrandTotal
            ).apply {
                alignment = Element.ALIGN_RIGHT
                spacingBefore = 12f
                spacingAfter = 16f
            }
            add(grandTotalParagraph)

            // Pied de page
            val dateFormat = java.text.SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            val footer = Paragraph(
                context.getString(string.harvest_generated_date, dateFormat.format(java.util.Date())),
                fontFooter
            ).apply {
                alignment = Element.ALIGN_RIGHT
            }
            add(footer)

            close()
        }
    }

}