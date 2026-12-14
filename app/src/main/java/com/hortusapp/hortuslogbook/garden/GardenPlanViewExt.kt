package com.hortusapp.hortuslogbook.garden

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.withSave
import android.util.Log
import com.hortusapp.hortuslogbook.EditorMode
import com.hortusapp.hortuslogbook.GardenPlan
import com.hortusapp.hortuslogbook.GardenPlot
import com.hortusapp.hortuslogbook.PlantPlacement
import com.hortusapp.hortuslogbook.R
import com.hortusapp.hortuslogbook.constants.PathTexture
import com.hortusapp.hortuslogbook.constants.PlotShape
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Version améliorée de GardenPlanView utilisant la nouvelle architecture d'éléments du jardin.
 * Cette classe garde la compatibilité avec les méthodes de la classe d'origine tout en
 * ajoutant le support pour les nouveaux types d'éléments.
 */
class GardenPlanViewExt @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // État du plan et des parcelles
    private var gardenPlan: GardenPlan? = null
    private var plots: List<GardenPlot> = emptyList()
    
    // État des éléments du jardin (nouvelle architecture)
    private var gardenElements = GardenElementsState()
    
    // Compatibilité avec l'ancienne architecture
    private var placements: Map<Int, List<PlantPlacement>> = emptyMap()

    // État de sélection
    private var selectedPlotId: Int? = null
    private var selectedElementId: Int? = null

    // Mode d'édition
    private var editorMode: EditorMode = EditorMode.VIEW
    private var currentDragPlotId: Int? = null
    private var currentDragElementId: Int? = null
    private var lastDragX = 0f
    private var lastDragY = 0f

    // Zoom et pan
    private var scaleFactor = 1f
    private var translateX = 0f
    private var translateY = 0f
    private val transformMatrix = Matrix()
    private val inverseMatrix = Matrix()

    // Pinceaux pour dessiner
    private val gridPaint = Paint().apply {
        color = Color.LTGRAY
        style = Paint.Style.STROKE
        strokeWidth = 1f
        isAntiAlias = true
    }

    private val plotStrokePaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = true
    }

    private val plotFillPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    private val selectedPlotPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.BLUE
        isAntiAlias = true
    }

    private val textPaint = Paint().apply {
        color = Color.BLACK
        textSize = 36f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
    }

    private val placementStrokePaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        isAntiAlias = true
    }

    private val placementFillPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
        alpha = 180 // Semi-transparent
    }

    private val completedPlacementPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
        alpha = 120
        color = Color.GRAY
    }
    
    private val perennialStrokePaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.argb(255, 0, 100, 0)  // Vert foncé pour les vivaces
        isAntiAlias = true
    }
    
    private val perennialFillPaint = Paint().apply {
        style = Paint.Style.FILL
        color = Color.argb(128, 0, 150, 0)  // Vert semi-transparent (50% d'opacité)
        isAntiAlias = true
    }
    
    private val pathFillPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
        alpha = 200 // Plus opaque pour les chemins
    }

    // Détection des gestes
    private val scaleGestureDetector = ScaleGestureDetector(context, ScaleListener())
    private val gestureDetector = GestureDetector(context, GestureListener())

    // Callbacks pour les interactions
    private var onPlotClickListener: ((GardenPlot) -> Unit)? = null
    private var onEmptyAreaClickListener: (() -> Unit)? = null
    
    // Callbacks pour les éléments (nouvelle architecture)
    private var onElementClickListener: ((GardenElement) -> Unit)? = null
    private var onElementDropListener: ((GardenElement, Float, Float) -> Unit)? = null
    
    // Callbacks pour la compatibilité
    private var onPlacementClickListener: ((PlantPlacement) -> Unit)? = null
    private var onPlotDropListener: ((GardenPlot, Float, Float) -> Unit)? = null
    private var onPlacementDropListener: ((PlantPlacement, Float, Float) -> Unit)? = null

    // Mise à jour des données
    fun setGardenPlan(plan: GardenPlan?) {
        this.gardenPlan = plan
        resetTransformation()
        invalidate()
    }

    private fun setPlots(plots: List<GardenPlot>) {
        this.plots = plots
        invalidate()
    }

    /**
     * Définit l'état complet des éléments du jardin (nouvelle architecture)
     */
    private fun setGardenElements(elements: GardenElementsState) {
        // Log les éléments reçus
        logGardenElements(elements)
        
        this.gardenElements = elements
        invalidate()
    }

    // Méthode de compatibilité avec l'ancienne architecture
    fun setPlacements(placements: Map<Int, List<PlantPlacement>>) {
        this.placements = placements
        invalidate()
    }

    private fun setSelectedPlotId(id: Int?) {
        this.selectedPlotId = id
        this.selectedElementId = null
        invalidate()
    }
    
    private fun setSelectedElementId(id: Int?) {
        this.selectedElementId = id
        this.selectedPlotId = null
        invalidate()
    }

    fun setEditorMode(mode: EditorMode) {
        this.editorMode = mode
        invalidate()
    }

    // Réinitialiser la transformation
    private fun resetTransformation() {
        scaleFactor = 1f
        translateX = 0f
        translateY = 0f
        updateTransformMatrix()
        invalidate()
    }

    // Mise à jour de la matrice de transformation
    private fun updateTransformMatrix() {
        transformMatrix.reset()
        transformMatrix.postTranslate(translateX, translateY)
        transformMatrix.postScale(scaleFactor, scaleFactor, width / 2f, height / 2f)

        // Calculer la matrice inverse pour convertir les coordonnées tactiles
        transformMatrix.invert(inverseMatrix)
    }

    // Listener pour le zoom
    private inner class ScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            scaleFactor *= detector.scaleFactor

            // Limiter le facteur d'échelle
            scaleFactor = scaleFactor.coerceIn(0.1f, 5.0f)

            updateTransformMatrix()
            invalidate()
            return true
        }
    }

    // Listener pour les gestes (pan et tap)
    private inner class GestureListener : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (currentDragPlotId == null && currentDragElementId == null) {
                // Pan du plan
                translateX -= distanceX
                translateY -= distanceY
                updateTransformMatrix()
                invalidate()
                return true
            }
            return false
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (editorMode == EditorMode.VIEW) {
                handleTap(e.x, e.y)
            }
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (editorMode == EditorMode.EDIT) {
                handleLongPress(e.x, e.y)
            }
        }
    }

    // Gestion des taps
    private fun handleTap(screenX: Float, screenY: Float) {
        // Convertir les coordonnées de l'écran en coordonnées du plan
        val planPoint = transformTouch(screenX, screenY)
        
        // Vérifier d'abord si on a cliqué sur un élément
        val element = findElementAt(planPoint.x, planPoint.y)
        if (element != null) {
            // Un élément a été trouvé
            onElementClickListener?.invoke(element)
            setSelectedElementId(element.id)
            
            // Compatibilité avec l'ancienne architecture
            if (element is PlantPlacementElement) {
                // Simuler un clic sur un PlantPlacement
                findOldPlacementById(element.id)?.let { oldPlacement ->
                    onPlacementClickListener?.invoke(oldPlacement)
                }
            }
            
            return
        }

        // Ensuite vérifier les parcelles
        val plot = findPlotAt(planPoint.x, planPoint.y)
        if (plot != null) {
            onPlotClickListener?.invoke(plot)
            setSelectedPlotId(plot.id)
        } else {
            // Clic sur une zone vide
            onEmptyAreaClickListener?.invoke()
            setSelectedPlotId(null)
            setSelectedElementId(null)
        }
    }

    // Gestion des appuis longs (pour démarrer le drag)
    private fun handleLongPress(screenX: Float, screenY: Float) {
        if (editorMode != EditorMode.EDIT) return

        val planPoint = transformTouch(screenX, screenY)

        // Vérifier d'abord les éléments
        val element = findElementAt(planPoint.x, planPoint.y)
        if (element != null) {
            currentDragElementId = element.id
            lastDragX = planPoint.x
            lastDragY = planPoint.y
            setSelectedElementId(element.id)
            return
        }

        // Ensuite vérifier les parcelles
        val plot = findPlotAt(planPoint.x, planPoint.y)
        if (plot != null) {
            currentDragPlotId = plot.id
            lastDragX = planPoint.x
            lastDragY = planPoint.y
            setSelectedPlotId(plot.id)
        }
    }

    // Trouver une parcelle à une position donnée
    private fun findPlotAt(x: Float, y: Float): GardenPlot? {
        // Parcourir les parcelles de la dernière à la première (pour avoir celle du dessus)
        for (i in plots.indices.reversed()) {
            val plot = plots[i]
            if (isPointInPlot(x, y, plot)) {
                return plot
            }
        }
        return null
    }

    // Trouver un élément à une position donnée
    private fun findElementAt(x: Float, y: Float): GardenElement? {
        // Chercher d'abord dans les chemins (sont affichés au-dessus)
        for (path in gardenElements.pathElements.reversed()) {
            if (isPointInElement(x, y, path)) {
                return path
            }
        }
        
        // Ensuite chercher dans les placements de plantes
        for ((_, placements) in gardenElements.plantPlacements) {
            for (placement in placements.reversed()) {
                if (isPointInElement(x, y, placement)) {
                    return placement
                }
            }
        }
        
        return null
    }
    
    // Méthode de compatibilité - trouver un ancien PlantPlacement par ID
    private fun findOldPlacementById(id: Int): PlantPlacement? {
        for ((_, placementsList) in placements) {
            val placement = placementsList.find { it.id == id }
            if (placement != null) {
                return placement
            }
        }
        return null
    }

    // Vérifier si un point est dans une parcelle
    private fun isPointInPlot(x: Float, y: Float, plot: GardenPlot): Boolean {
        // Obtenir les coordonnées relatifs à la position de la parcelle
        val dx = x - plot.xPosition
        val dy = y - plot.yPosition

        // Si la parcelle est tournée, appliquer la rotation inverse
        val rotatedPoint = if (plot.rotationDegrees != 0f) {
            val radians = Math.toRadians(-plot.rotationDegrees.toDouble())
            val cos = cos(radians).toFloat()
            val sin = sin(radians).toFloat()

            PointF(
                dx * cos - dy * sin,
                dx * sin + dy * cos
            )
        } else {
            PointF(dx, dy)
        }

        // Vérifier si le point est à l'intérieur selon la forme
        return when (plot.shape) {
            PlotShape.RECTANGLE -> {
                val halfWidth = plot.widthCm / 2f
                val halfHeight = plot.heightCm / 2f
                rotatedPoint.x >= -halfWidth && rotatedPoint.x <= halfWidth &&
                        rotatedPoint.y >= -halfHeight && rotatedPoint.y <= halfHeight
            }
            PlotShape.CIRCLE -> {
                val radius = min(plot.widthCm, plot.heightCm) / 2f
                rotatedPoint.x * rotatedPoint.x + rotatedPoint.y * rotatedPoint.y <= radius * radius
            }
            PlotShape.TRIANGLE -> {
                val halfWidth = plot.widthCm / 2f
                val halfHeight = plot.heightCm / 2f

                // Vérifier si le point est dans le triangle
                val ax = -halfWidth
                val cx = 0f
                val cy = -halfHeight

                val d = (halfHeight - cy) * (ax - cx) + (cx - halfWidth) * (halfHeight - cy)
                val a = ((halfHeight - cy) * (rotatedPoint.x - cx) + (cx - halfWidth) * (rotatedPoint.y - cy)) / d
                val b = ((cy - halfHeight) * (rotatedPoint.x - cx) + (ax - cx) * (rotatedPoint.y - cy)) / d
                val c = 1 - a - b

                a in 0.0..1.0 && b >= 0 && b <= 1 && c >= 0 && c <= 1
            }
        }
    }

    // Vérifier si un point est dans un élément
    private fun isPointInElement(x: Float, y: Float, element: GardenElement): Boolean {
        // Obtenir les coordonnées relatifs à la position de l'élément
        val dx = x - element.xPosition
        val dy = y - element.yPosition

        // Si l'élément est tourné, appliquer la rotation inverse
        val rotatedPoint = if (element.rotationDegrees != 0f) {
            val radians = Math.toRadians(-element.rotationDegrees.toDouble())
            val cos = cos(radians).toFloat()
            val sin = sin(radians).toFloat()

            PointF(
                dx * cos - dy * sin,
                dx * sin + dy * cos
            )
        } else {
            PointF(dx, dy)
        }

        val halfWidth = element.widthCm / 2f
        val halfHeight = element.heightCm / 2f

        // Déterminer la forme selon le type d'élément
        return when (element) {
            is PathElement -> {
                // Les chemins sont toujours des rectangles
                rotatedPoint.x >= -halfWidth && rotatedPoint.x <= halfWidth &&
                        rotatedPoint.y >= -halfHeight && rotatedPoint.y <= halfHeight
            }
            is PlantPlacementElement -> {
                if (element.isCircular) {
                    // Forme circulaire
                    val radius = min(halfWidth, halfHeight)
                    rotatedPoint.x * rotatedPoint.x + rotatedPoint.y * rotatedPoint.y <= radius * radius
                } else {
                    // Forme rectangulaire
                    rotatedPoint.x >= -halfWidth && rotatedPoint.x <= halfWidth &&
                            rotatedPoint.y >= -halfHeight && rotatedPoint.y <= halfHeight
                }
            }
            else -> {
                // Par défaut, utiliser un rectangle
                rotatedPoint.x >= -halfWidth && rotatedPoint.x <= halfWidth &&
                        rotatedPoint.y >= -halfHeight && rotatedPoint.y <= halfHeight
            }
        }
    }

    // Transformer les coordonnées tactiles en coordonnées du plan
    private fun transformTouch(screenX: Float, screenY: Float): PointF {
        val points = floatArrayOf(screenX, screenY)
        inverseMatrix.mapPoints(points)
        return PointF(points[0], points[1])
    }

    // Dessiner le plan
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Log les statistiques de dessin
        logDrawingStats()

        canvas.withSave {
            // Appliquer les transformations
            canvas.setMatrix(transformMatrix)

            // Dessiner la grille
            drawGrid(canvas)

            // Dessiner les parcelles
            for (plot in plots) {
                drawPlot(canvas, plot)
            }

            // Dessiner les chemins en premier
            for (path in gardenElements.pathElements) {
                drawPathElement(canvas, path)
            }
            
            // Dessiner les placements de plantes
            for ((_, placements) in gardenElements.plantPlacements) {
                for (placement in placements) {
                    drawPlantElement(canvas, placement)
                }
            }
        }
    }

    // Dessiner la grille
    private fun drawGrid(canvas: Canvas) {
        val plan = gardenPlan ?: return

        val gridSize = plan.gridSizeCm.toFloat()
        val width = plan.widthCm.toFloat()
        val height = plan.heightCm.toFloat()

        // Calculer les limites de la grille
        val left = -width / 2
        val top = -height / 2
        val right = width / 2
        val bottom = height / 2

        // Dessiner le fond du plan
        val planRect = RectF(left, top, right, bottom)
        val backgroundColor = ContextCompat.getColor(context, R.color.garden_plan_background)
        val backgroundPaint = Paint().apply {
            color = backgroundColor
            style = Paint.Style.FILL
        }
        canvas.drawRect(planRect, backgroundPaint)

        // Dessiner les lignes verticales
        var x = left
        while (x <= right) {
            canvas.drawLine(x, top, x, bottom, gridPaint)
            x += gridSize
        }

        // Dessiner les lignes horizontales
        var y = top
        while (y <= bottom) {
            canvas.drawLine(left, y, right, y, gridPaint)
            y += gridSize
        }
    }

    // Dessiner une parcelle
    private fun drawPlot(canvas: Canvas, plot: GardenPlot) {
        // Déterminer la couleur de la parcelle
        val plotColor = plot.color ?: ContextCompat.getColor(context, R.color.plot_default_color)

        // Configurer les pinceaux
        plotFillPaint.color = plotColor
        plotStrokePaint.color = getDarkerColor(plotColor)

        // Créer et configurer le chemin pour la forme
        val path = createPlotPath(plot)

        // Appliquer la rotation si nécessaire
        val cx = plot.xPosition
        val cy = plot.yPosition

        canvas.withSave {
            // Translater pour que la rotation se fasse autour du centre de la parcelle
            canvas.translate(cx, cy)
            canvas.rotate(plot.rotationDegrees)

            // Dessiner la parcelle
            canvas.drawPath(path, plotFillPaint)
            canvas.drawPath(path, plotStrokePaint)

            // Si la parcelle est sélectionnée, dessiner un contour de sélection
            if (plot.id == selectedPlotId) {
                canvas.drawPath(path, selectedPlotPaint)
            }

            // Dessiner le nom de la parcelle
            textPaint.color = getContrastColor(plotColor)
            canvas.drawText(plot.name, 0f, 0f, textPaint)
        }
    }

    // Créer le chemin pour une parcelle
    private fun createPlotPath(plot: GardenPlot): Path {
        val path = Path()
        val halfWidth = plot.widthCm / 2f
        val halfHeight = plot.heightCm / 2f

        when (plot.shape) {
            PlotShape.RECTANGLE -> {
                path.addRect(
                    -halfWidth, -halfHeight,
                    halfWidth, halfHeight,
                    Path.Direction.CW
                )
            }
            PlotShape.CIRCLE -> {
                val radius = min(halfWidth, halfHeight)
                path.addCircle(0f, 0f, radius, Path.Direction.CW)
            }
            PlotShape.TRIANGLE -> {
                path.moveTo(0f, -halfHeight)  // Sommet supérieur
                path.lineTo(-halfWidth, halfHeight)  // Coin inférieur gauche
                path.lineTo(halfWidth, halfHeight)   // Coin inférieur droit
                path.close()  // Revenir au point de départ
            }
        }

        return path
    }
    
    // Dessiner un élément de chemin
    private fun drawPathElement(canvas: Canvas, path: PathElement) {
        // Position et dimensions
        val cx = path.xPosition
        val cy = path.yPosition
        val halfWidth = path.widthCm / 2f
        val halfHeight = path.heightCm / 2f
        
        canvas.withSave {
            // Translater et pivoter
            canvas.translate(cx, cy)
            canvas.rotate(path.rotationDegrees)
            
            // Créer un rectangle pour le chemin
            val rect = RectF(-halfWidth, -halfHeight, halfWidth, halfHeight)
            
            // Déterminer si on utilise une couleur personnalisée
            val hasCustomColor = path.color != null
            
            if (hasCustomColor) {
                // Utiliser la couleur personnalisée directement
                val customColor = path.color!!
                
                // Configurer les pinceaux avec la couleur personnalisée
                pathFillPaint.color = customColor
                placementStrokePaint.color = getDarkerColor(customColor)
                
                // Dessiner simplement un rectangle coloré sans texture
                canvas.drawRect(rect, pathFillPaint)
                canvas.drawRect(rect, placementStrokePaint)
            } else {
                // Utiliser la couleur basée sur la texture
                val textureColor = determinePathColor(path.pathTexture)
                
                // Configurer les pinceaux
                pathFillPaint.color = textureColor
                placementStrokePaint.color = getDarkerColor(textureColor)
                
                // Dessiner le chemin avec sa texture
                drawPathWithTexture(canvas, rect, path.pathTexture, pathFillPaint, placementStrokePaint)
            }
            
            // Si le chemin est sélectionné, dessiner un contour de sélection
            if (path.id == selectedElementId) {
                canvas.drawRect(rect, selectedPlotPaint)
            }
            
            // Ne pas dessiner le texte "Path" sur le chemin
            
            // Réinitialiser la taille du texte (au cas où)
            textPaint.textSize = 36f
        }
    }
    
    // Dessiner un élément de plante
    private fun drawPlantElement(canvas: Canvas, plant: PlantPlacementElement) {
        // Déterminer la couleur selon le type de plante
        val plantColor = if (plant.isPerennial) {
            ContextCompat.getColor(context, R.color.perennial_plant_color)
        } else if (plant.isAnnual) {
            ContextCompat.getColor(context, R.color.annual_plant_color)
        } else {
            ContextCompat.getColor(context, com.google.android.material.R.color.design_default_color_secondary)
        }
        
        // Configurer les pinceaux
        placementFillPaint.color = plantColor
        placementStrokePaint.color = getDarkerColor(plantColor)
        
        // Position et dimensions
        val cx = plant.xPosition
        val cy = plant.yPosition
        val halfWidth = plant.widthCm / 2f
        val halfHeight = plant.heightCm / 2f
        
        canvas.withSave {
            // Translater et pivoter
            canvas.translate(cx, cy)
            canvas.rotate(plant.rotationDegrees)
            
            if (plant.isPerennial) {
                // Dessiner une plante vivace
                if (plant.isCircular) {
                    // Cercle pour vivace
                    val radius = min(halfWidth, halfHeight)
                    if (plant.completed) {
                        canvas.drawCircle(0f, 0f, radius, completedPlacementPaint)
                    } else {
                        // Pour les vivaces, on dessine d'abord le remplissage semi-transparent
                        canvas.drawCircle(0f, 0f, radius, perennialFillPaint)
                        // Puis le contour à 100% d'opacité
                        canvas.drawCircle(0f, 0f, radius, perennialStrokePaint)
                    }
                } else {
                    // Rectangle pour vivace
                    val rect = RectF(-halfWidth, -halfHeight, halfWidth, halfHeight)
                    if (plant.completed) {
                        canvas.drawRect(rect, completedPlacementPaint)
                    } else {
                        // Pour les vivaces, on dessine d'abord le remplissage semi-transparent
                        canvas.drawRect(rect, perennialFillPaint)
                        // Puis le contour à 100% d'opacité
                        canvas.drawRect(rect, perennialStrokePaint)
                    }
                }
                
                // Pour les vivaces, ne pas afficher le nom
                
            } else if (plant.isAnnual) {
                // Dessiner une plante annuelle
                if (plant.isCircular) {
                    // Cercle pour annuelle
                    val radius = min(halfWidth, halfHeight)
                    if (plant.completed) {
                        canvas.drawCircle(0f, 0f, radius, completedPlacementPaint)
                    } else {
                        canvas.drawCircle(0f, 0f, radius, placementFillPaint)
                        canvas.drawCircle(0f, 0f, radius, placementStrokePaint)
                    }
                } else {
                    // Rectangle pour annuelle
                    val rect = RectF(-halfWidth, -halfHeight, halfWidth, halfHeight)
                    if (plant.completed) {
                        canvas.drawRect(rect, completedPlacementPaint)
                    } else {
                        canvas.drawRect(rect, placementFillPaint)
                        canvas.drawRect(rect, placementStrokePaint)
                    }
                }
                
                // Afficher le nom de la plante annuelle
                textPaint.color = getContrastColor(plantColor)
                canvas.drawText(plant.name, 0f, 0f, textPaint)
                
            } else {
                // Autre type de plante (ni vivace, ni annuelle)
                val rect = RectF(-halfWidth, -halfHeight, halfWidth, halfHeight)
                if (plant.completed) {
                    canvas.drawRect(rect, completedPlacementPaint)
                } else {
                    canvas.drawRect(rect, placementFillPaint)
                    canvas.drawRect(rect, placementStrokePaint)
                }
                
                // Afficher le nom
                textPaint.color = getContrastColor(plantColor)
                canvas.drawText(plant.name, 0f, 0f, textPaint)
            }
            
            // Si l'élément est sélectionné, dessiner un contour de sélection
            if (plant.id == selectedElementId) {
                if (plant.isCircular) {
                    val radius = min(halfWidth, halfHeight)
                    canvas.drawCircle(0f, 0f, radius, selectedPlotPaint)
                } else {
                    val rect = RectF(-halfWidth, -halfHeight, halfWidth, halfHeight)
                    canvas.drawRect(rect, selectedPlotPaint)
                }
            }
        }
    }
    
    // Déterminer la couleur pour un chemin en fonction de sa texture
    private fun determinePathColor(textureKey: String): Int {
        return when (textureKey) {
            PathTexture.CONCRETE.storageKey -> ContextCompat.getColor(context, R.color.path_texture_concrete)
            PathTexture.WOOD_CHIPS.storageKey -> ContextCompat.getColor(context, R.color.path_texture_wood_chips)
            PathTexture.STRAW.storageKey -> ContextCompat.getColor(context, R.color.path_texture_straw)
            PathTexture.STEPPING_STONES.storageKey -> ContextCompat.getColor(context, R.color.path_texture_stepping_stones)
            PathTexture.GRAVEL.storageKey -> ContextCompat.getColor(context, R.color.path_texture_gravel)
            PathTexture.MULCH.storageKey -> ContextCompat.getColor(context, R.color.path_texture_mulch)
            else -> ContextCompat.getColor(context, R.color.path_texture_default)
        }
    }
    
    // Dessiner un chemin avec sa texture
    private fun drawPathWithTexture(canvas: Canvas, rect: RectF, textureKey: String, fillPaint: Paint, strokePaint: Paint) {
        // D'abord dessiner le fond
        canvas.drawRect(rect, fillPaint)
        canvas.drawRect(rect, strokePaint)
        
        // Si on utilise une couleur personnalisée (non dérivée de la texture), ne pas ajouter les motifs de texture
        val isUsingCustomColor = fillPaint.color != determinePathColor(textureKey)
        
        if (!isUsingCustomColor) {
            // Ajouter des motifs selon la texture
            when (textureKey) {
                PathTexture.CONCRETE.storageKey -> drawConcreteTexture(canvas, rect)
                PathTexture.WOOD_CHIPS.storageKey -> drawWoodChipsTexture(canvas, rect)
                PathTexture.STRAW.storageKey -> drawStrawTexture(canvas, rect)
                PathTexture.STEPPING_STONES.storageKey -> drawSteppingStonesTexture(canvas, rect)
                PathTexture.GRAVEL.storageKey -> drawGravelTexture(canvas, rect)
                PathTexture.MULCH.storageKey -> drawMulchTexture(canvas, rect)
            }
        }
    }
    
    // Textures spécifiques pour les chemins
    private fun drawConcreteTexture(canvas: Canvas, rect: RectF) {
        val concretePaint = Paint().apply {
            color = Color.DKGRAY
            style = Paint.Style.STROKE
            strokeWidth = 1f
            alpha = 60
        }
        
        // Lignes de jointure du béton
        val spacing = rect.width() / 4
        for (i in 1..3) {
            val x = rect.left + i * spacing
            canvas.drawLine(x, rect.top, x, rect.bottom, concretePaint)
        }
        
        for (i in 1..3) {
            val y = rect.top + i * (rect.height() / 4)
            canvas.drawLine(rect.left, y, rect.right, y, concretePaint)
        }
    }
    
    private fun drawWoodChipsTexture(canvas: Canvas, rect: RectF) {
        val woodChipPaint = Paint().apply {
            color = Color.rgb(80, 40, 0)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        
        // Lignes courtes dans différentes directions pour simuler des copeaux de bois
        val random = java.util.Random(rect.hashCode().toLong())
        for (i in 0..20) {
            val startX = rect.left + random.nextFloat() * rect.width()
            val startY = rect.top + random.nextFloat() * rect.height()
            val endX = startX + (random.nextFloat() * 20 - 10)
            val endY = startY + (random.nextFloat() * 20 - 10)
            
            // S'assurer que les lignes restent dans le rectangle
            if (endX >= rect.left && endX <= rect.right && endY >= rect.top && endY <= rect.bottom) {
                canvas.drawLine(startX, startY, endX, endY, woodChipPaint)
            }
        }
    }
    
    private fun drawStrawTexture(canvas: Canvas, rect: RectF) {
        val strawPaint = Paint().apply {
            color = Color.rgb(210, 180, 50)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        
        // Lignes principalement horizontales pour simuler la paille
        for (i in 0..15) {
            val y = rect.top + (i + 0.5f) * (rect.height() / 16)
            val startX = rect.left
            val endX = rect.right
            
            canvas.drawLine(startX, y, endX, y, strawPaint)
        }
    }
    
    private fun drawSteppingStonesTexture(canvas: Canvas, rect: RectF) {
        val stonePaint = Paint().apply {
            color = Color.DKGRAY
            style = Paint.Style.FILL
        }
        
        // Dessiner quelques cercles pour représenter les pierres
        val stoneRadius = rect.width() / 8
        val centerX = rect.centerX()
        val startY = rect.top + stoneRadius
        val endY = rect.bottom - stoneRadius
        val stepCount = 5
        
        for (i in 0 until stepCount) {
            val y = startY + i * (endY - startY) / (stepCount - 1)
            // Alterner les pierres de gauche à droite
            val x = if (i % 2 == 0) centerX - stoneRadius else centerX + stoneRadius
            canvas.drawCircle(x, y, stoneRadius, stonePaint)
        }
    }
    
    private fun drawGravelTexture(canvas: Canvas, rect: RectF) {
        val gravelPaint = Paint().apply {
            color = Color.DKGRAY
            style = Paint.Style.FILL
            alpha = 150
        }
        
        // Petits points pour simuler du gravier
        val random = java.util.Random(rect.hashCode().toLong())
        for (i in 0..50) {
            val x = rect.left + random.nextFloat() * rect.width()
            val y = rect.top + random.nextFloat() * rect.height()
            val size = 1f + random.nextFloat() * 3
            
            canvas.drawCircle(x, y, size, gravelPaint)
        }
    }
    
    private fun drawMulchTexture(canvas: Canvas, rect: RectF) {
        val mulchPaint = Paint().apply {
            color = Color.rgb(60, 30, 10)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            alpha = 120
        }
        
        // Courtes lignes épaisses pour simuler le paillis
        val random = java.util.Random(rect.hashCode().toLong())
        for (i in 0..15) {
            val startX = rect.left + random.nextFloat() * rect.width()
            val startY = rect.top + random.nextFloat() * rect.height()
            val angle = random.nextFloat() * 360
            val length = 5f + random.nextFloat() * 15
            
            val radians = Math.toRadians(angle.toDouble())
            val endX = startX + (length * cos(radians)).toFloat()
            val endY = startY + (length * sin(radians)).toFloat()
            
            // S'assurer que les lignes restent dans le rectangle
            if (endX >= rect.left && endX <= rect.right && endY >= rect.top && endY <= rect.bottom) {
                canvas.drawLine(startX, startY, endX, endY, mulchPaint)
            }
        }
    }

    // Obtenir une couleur plus foncée pour les contours
    private fun getDarkerColor(color: Int): Int {
        val factor = 0.8f
        val a = Color.alpha(color)
        val r = (Color.red(color) * factor).toInt()
        val g = (Color.green(color) * factor).toInt()
        val b = (Color.blue(color) * factor).toInt()
        return Color.argb(a, r, g, b)
    }

    // Obtenir une couleur qui contraste avec la couleur de fond
    private fun getContrastColor(backgroundColor: Int): Int {
        val r = Color.red(backgroundColor)
        val g = Color.green(backgroundColor)
        val b = Color.blue(backgroundColor)

        // Calculer la luminosité (formule YIQ)
        val yiq = ((r * 299) + (g * 587) + (b * 114)) / 1000

        // Si la luminosité est supérieure à 128, utiliser du noir, sinon du blanc
        return if (yiq >= 128) Color.BLACK else Color.WHITE
    }

    // Afficher des informations de débogage sur les éléments du jardin
    private fun logGardenElements(elements: GardenElementsState) {
        Log.d("GardenPlanView", "=== Éléments du jardin ===")
        Log.d("GardenPlanView", "Total éléments: ${elements.totalElementsCount}")
        
        // Chemins
        Log.d("GardenPlanView", "Chemins: ${elements.pathElements.size}")
        elements.pathElements.forEach { path ->
            Log.d("GardenPlanView", "  - Chemin ${path.id}: ${path.name}, " +
                    "texture=${path.pathTexture}, " +
                    "position=(${path.xPosition},${path.yPosition}), " +
                    "dimensions=${path.widthCm}x${path.heightCm}")
        }
        
        // Placements de plantes
        Log.d("GardenPlanView", "Plantes: ${elements.plantPlacements.values.sumOf { it.size }}")
        Log.d("GardenPlanView", "  - Vivaces: ${elements.perennialCount}")
        Log.d("GardenPlanView", "  - Annuelles: ${elements.annualCount}")
    }
    
    // Afficher des informations de débogage sur le dessin
    private fun logDrawingStats() {
        Log.d("GardenPlanView", "=== Dessin du plan ===")
        Log.d("GardenPlanView", "Parcelles: ${plots.size}")
        Log.d("GardenPlanView", "Chemins: ${gardenElements.pathElements.size}")
        Log.d("GardenPlanView", "Placements: ${gardenElements.plantPlacements.values.sumOf { it.size }}")
    }

    // Gestion des événements tactiles
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val planPoint = transformTouch(event.x, event.y)

        // Gérer le drag en mode édition
        if (editorMode == EditorMode.EDIT) {
            when (event.action) {
                MotionEvent.ACTION_MOVE -> {
                    // Déplacement d'une parcelle
                    currentDragPlotId?.let { plotId ->
                        val deltaX = planPoint.x - lastDragX
                        val deltaY = planPoint.y - lastDragY

                        // Trouver la parcelle
                        val plot = plots.find { it.id == plotId } ?: return@let

                        // Mettre à jour la position temporairement
                        val updatedPlot = plot.copy(
                            xPosition = plot.xPosition + deltaX,
                            yPosition = plot.yPosition + deltaY
                        )

                        // Remplacer temporairement dans la liste
                        val plotIndex = plots.indexOf(plot)
                        if (plotIndex >= 0) {
                            val mutablePlots = plots.toMutableList()
                            mutablePlots[plotIndex] = updatedPlot
                            setPlots(mutablePlots)
                        }

                        lastDragX = planPoint.x
                        lastDragY = planPoint.y
                        return true
                    }

                    // Déplacement d'un élément
                    currentDragElementId?.let { elementId ->
                        val deltaX = planPoint.x - lastDragX
                        val deltaY = planPoint.y - lastDragY
                        
                        // Trouver l'élément
                        val element = findElementByIdFromGardenElements(elementId)
                        if (element != null) {
                            // Mettre à jour temporairement la position de l'élément
                            when (element) {
                                is PathElement -> {
                                    // Mettre à jour le chemin
                                    val updatedPaths = gardenElements.pathElements.toMutableList()
                                    val pathIndex = updatedPaths.indexOfFirst { it.id == elementId }
                                    if (pathIndex >= 0) {
                                        val path = updatedPaths[pathIndex]
                                        updatedPaths[pathIndex] = PathElement(
                                            id = path.id,
                                            gardenPlotId = path.gardenPlotId,
                                            name = path.name,
                                            xPosition = path.xPosition + deltaX,
                                            yPosition = path.yPosition + deltaY,
                                            widthCm = path.widthCm,
                                            heightCm = path.heightCm,
                                            rotationDegrees = path.rotationDegrees,
                                            pathTexture = path.pathTexture
                                        )
                                        
                                        setGardenElements(gardenElements.copy(pathElements = updatedPaths))
                                    }
                                }
                                is PlantPlacementElement -> {
                                    // Mettre à jour la plante
                                    val updatedPlantPlacements = gardenElements.plantPlacements.toMutableMap()
                                    for ((plotId, placements) in updatedPlantPlacements) {
                                        val plantIndex = placements.indexOfFirst { it.id == elementId }
                                        if (plantIndex >= 0) {
                                            val plant = placements[plantIndex]
                                            val updatedPlant = PlantPlacementElement(
                                                id = plant.id,
                                                gardenPlotId = plant.gardenPlotId,
                                                name = plant.name,
                                                xPosition = plant.xPosition + deltaX,
                                                yPosition = plant.yPosition + deltaY,
                                                widthCm = plant.widthCm,
                                                heightCm = plant.heightCm,
                                                rotationDegrees = plant.rotationDegrees,
                                                seedId = plant.seedId,
                                                perennialId = plant.perennialId,
                                                plantingDate = plant.plantingDate,
                                                activityId = plant.activityId,
                                                completed = plant.completed,
                                                completedDate = plant.completedDate,
                                                isCircular = plant.isCircular
                                            )
                                            
                                            val updatedPlacements = placements.toMutableList()
                                            updatedPlacements[plantIndex] = updatedPlant
                                            updatedPlantPlacements[plotId] = updatedPlacements
                                            
                                            setGardenElements(gardenElements.copy(plantPlacements = updatedPlantPlacements))
                                            break
                                        }
                                    }
                                }
                            }
                        }
                        
                        lastDragX = planPoint.x
                        lastDragY = planPoint.y
                        return true
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // Fin du déplacement d'une parcelle
                    if (currentDragPlotId != null) {
                        val plotId = currentDragPlotId!!
                        currentDragPlotId = null

                        // Trouver la parcelle
                        val plot = plots.find { it.id == plotId }
                        if (plot != null) {
                            // Appeler le listener pour enregistrer le déplacement
                            onPlotDropListener?.invoke(plot, plot.xPosition, plot.yPosition)
                        }
                        return true
                    }

                    // Fin du déplacement d'un élément
                    if (currentDragElementId != null) {
                        val elementId = currentDragElementId!!
                        currentDragElementId = null
                        
                        // Trouver l'élément
                        val element = findElementByIdFromGardenElements(elementId)
                        if (element != null) {
                            // Appeler le listener pour enregistrer le déplacement
                            onElementDropListener?.invoke(element, element.xPosition, element.yPosition)
                            
                            // Compatibilité avec l'ancienne architecture
                            if (element is PlantPlacementElement) {
                                findOldPlacementById(element.id)?.let { oldPlacement ->
                                    onPlacementDropListener?.invoke(oldPlacement, element.xPosition, element.yPosition)
                                }
                            }
                        }
                        return true
                    }
                }
            }
        }

        // Gérer le zoom et le pan
        scaleGestureDetector.onTouchEvent(event)
        return gestureDetector.onTouchEvent(event) || super.onTouchEvent(event)
    }
    
    // Trouver un élément par ID dans les GardenElements
    private fun findElementByIdFromGardenElements(id: Int): GardenElement? {
        // Chercher dans les chemins
        val path = gardenElements.pathElements.find { it.id == id }
        if (path != null) return path
        
        // Chercher dans les placements de plantes
        for ((_, placements) in gardenElements.plantPlacements) {
            val plant = placements.find { it.id == id }
            if (plant != null) return plant
        }
        
        return null
    }
}