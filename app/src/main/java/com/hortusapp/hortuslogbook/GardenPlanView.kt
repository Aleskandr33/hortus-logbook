package com.hortusapp.hortuslogbook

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
import com.hortusapp.hortuslogbook.constants.PlacementShape
import com.hortusapp.hortuslogbook.constants.PathTexture
import com.hortusapp.hortuslogbook.constants.PlotShape
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class GardenPlanView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // État du plan et des parcelles
    private var gardenPlan: GardenPlan? = null
    private var plots: List<GardenPlot> = emptyList()
    private var placements: Map<Int, List<PlantPlacement>> = emptyMap()

    // État de sélection
    private var selectedPlotId: Int? = null
    private var selectedPlacementId: Int? = null

    // Mode d'édition
    private var editorMode: EditorMode = EditorMode.VIEW
    private var currentDragPlotId: Int? = null
    private var currentDragPlacementId: Int? = null
    private var lastDragX = 0f
    private var lastDragY = 0f

    // Zoom et pan
    private var scaleFactor = 1f
    private var translateX = 0f
    private var translateY = 0f
    private val transformMatrix = Matrix()
    private val inverseMatrix = Matrix()

    // Pinceau pour dessiner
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

    // Détection des gestes
    private val scaleGestureDetector = ScaleGestureDetector(context, ScaleListener())
    private val gestureDetector = GestureDetector(context, GestureListener()).apply {
        // Activer la détection des double-clics
        setIsLongpressEnabled(true)
    }

    // Callbacks pour les interactions
    var onPlotClickListener: ((GardenPlot) -> Unit)? = null
    // onPlotLongClickListener n'est plus utilisé car le gestionnaire de glisser-déposer (drag & drop)
    // gère maintenant les appuis longs dans la méthode handleLongPress
    var onEmptyAreaClickListener: (() -> Unit)? = null
    var onPlacementClickListener: ((PlantPlacement) -> Unit)? = null
    var onPlotDropListener: ((GardenPlot, Float, Float) -> Unit)? = null
    var onPlacementDropListener: ((PlantPlacement, Float, Float) -> Unit)? = null
    var onPlotDoubleClickListener: ((GardenPlot) -> Unit)? = null
    var onPlacementDoubleClickListener: ((PlantPlacement) -> Unit)? = null

    // Mise à jour des données
    fun setGardenPlan(plan: GardenPlan?) {
        this.gardenPlan = plan
        resetTransformation()
        invalidate()
    }

    fun setPlots(plots: List<GardenPlot>) {
        this.plots = plots
        invalidate()
    }

    fun setPlacements(placements: Map<Int, List<PlantPlacement>>) {
        // Optimisation : traitement des vivaces et chemins non associés
        val finalMap = placements.toMutableMap()
        val perennials = placements.values.flatten().filter { it.perennialId != null }
        
        // Traitement des vivaces orphelines
        if (perennials.isNotEmpty()) {
            val perennialsByPlot = perennials.groupBy { it.gardenPlotId }
            
            for ((plotId, plotPerennials) in perennialsByPlot) {
                if (!finalMap.containsKey(plotId) || finalMap[plotId]?.none { it.perennialId != null } == true) {
                    finalMap[plotId] = plotPerennials
                }
            }
            
            if (perennials.isNotEmpty() && perennialsByPlot.isEmpty()) {
                val specialPlotId = placements.keys.firstOrNull() ?: 1
                finalMap[specialPlotId] = perennials
            }
        }
        
        this.placements = finalMap
        invalidate()
    }

    fun setSelectedPlotId(id: Int?) {
        this.selectedPlotId = id
        this.selectedPlacementId = null
        invalidate()
    }

    private fun setSelectedPlacementId(id: Int?) {
        this.selectedPlacementId = id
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
            if (currentDragPlotId == null && currentDragPlacementId == null) {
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
        
        override fun onDoubleTap(e: MotionEvent): Boolean {
            // Gestion du double-clic pour ouvrir les dialogues d'édition
            if (editorMode == EditorMode.EDIT) {
                handleDoubleTap(e.x, e.y)
                return true
            }
            return false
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
        android.util.Log.d("GardenPlanView", "Tap détecté aux coordonnées du plan: (${planPoint.x}, ${planPoint.y})")

        // Vérifier d'abord si on a cliqué sur une plante vivace (pas une annuelle)
        val placement = findPlacementAt(planPoint.x, planPoint.y)
        if (placement != null) {
            android.util.Log.d("GardenPlanView", "Placement trouvé: ${placement.name}, perennialId=${placement.perennialId}, seedId=${placement.seedId}")

            if (placement.perennialId != null) {
                // C'est une plante vivace, traiter le clic sur la plante
                android.util.Log.d("GardenPlanView", "Clic sur une plante vivace")
                onPlacementClickListener?.invoke(placement)
                setSelectedPlacementId(placement.id)
                return
            } else if (placement.seedId != null) {
                // C'est une plante annuelle, on va la gérer en même temps que la parcelle
                android.util.Log.d("GardenPlanView", "Plante annuelle détectée, poursuivre avec vérification parcelle")
            }
        } else {
            android.util.Log.d("GardenPlanView", "Aucun placement trouvé au point de clic")
        }

        // Ensuite vérifier les parcelles
        val plot = findPlotAt(planPoint.x, planPoint.y)
        if (plot != null) {
            android.util.Log.d("GardenPlanView", "Parcelle trouvée: ${plot.name}")
            onPlotClickListener?.invoke(plot)
            setSelectedPlotId(plot.id)

            // Si on a une plante annuelle cliquée, la gérer séparément
            // (même si on a aussi cliqué sur la parcelle)
            if (editorMode == EditorMode.VIEW && placement != null && placement.seedId != null) {
                // C'est une plante annuelle qui a été cliquée
                android.util.Log.d("GardenPlanView", "Clic sur une plante annuelle: ${placement.name}")
                onPlacementClickListener?.invoke(placement)
                return
            }
        } else {
            // Clic sur une zone vide
            android.util.Log.d("GardenPlanView", "Clic sur une zone vide")
            onEmptyAreaClickListener?.invoke()
            setSelectedPlotId(null)
            setSelectedPlacementId(null)
        }
    }

    // Gestion des appuis longs (pour démarrer le drag)
    private fun handleLongPress(screenX: Float, screenY: Float) {
        if (editorMode != EditorMode.EDIT) return

        val planPoint = transformTouch(screenX, screenY)

        // Vérifier d'abord les placements - plantes vivaces et chemins sont déplaçables individuellement
        val placement = findPlacementAt(planPoint.x, planPoint.y)
        if (placement != null && (placement.perennialId != null || placement.shapeType == PlacementShape.PATH.storageKey)) {
            android.util.Log.d("GardenPlanView", "Début du drag pour un élément: ${placement.name}, type: ${if (placement.perennialId != null) "vivace" else "chemin"}")
            currentDragPlacementId = placement.id
            lastDragX = planPoint.x
            lastDragY = planPoint.y
            setSelectedPlacementId(placement.id)
            return
        }

        // Ensuite vérifier les parcelles
        val plot = findPlotAt(planPoint.x, planPoint.y)
        if (plot != null) {
            // Définir la parcelle comme en cours de déplacement
            currentDragPlotId = plot.id
            lastDragX = planPoint.x
            lastDragY = planPoint.y
            setSelectedPlotId(plot.id)

            // Ne pas appeler onPlotLongClickListener ici
            // pour éviter d'ouvrir le dialogue d'édition pendant le drag
        }
    }
    
    // Gestion des double-clics pour l'édition
    private fun handleDoubleTap(screenX: Float, screenY: Float) {
        if (editorMode != EditorMode.EDIT) return
        
        val planPoint = transformTouch(screenX, screenY)
        android.util.Log.d("GardenPlanView", "Double-clic détecté aux coordonnées du plan: (${planPoint.x}, ${planPoint.y})")
        
        // Vérifier d'abord les placements (chemins et vivaces)
        val placement = findPlacementAt(planPoint.x, planPoint.y)
        if (placement != null) {
            android.util.Log.d("GardenPlanView", "Placement trouvé pour double-clic: ${placement.name}, type: ${if (placement.perennialId != null) "vivace" else if (placement.shapeType == PlacementShape.PATH.storageKey) "chemin" else "autre"}")
            
            // Sélectionner le placement et notifier le listener
            setSelectedPlacementId(placement.id)
            onPlacementDoubleClickListener?.invoke(placement)
            return
        }
        
        // Ensuite vérifier les parcelles
        val plot = findPlotAt(planPoint.x, planPoint.y)
        if (plot != null) {
            android.util.Log.d("GardenPlanView", "Parcelle trouvée pour double-clic: ${plot.name}")
            
            // Sélectionner la parcelle et notifier le listener
            setSelectedPlotId(plot.id)
            onPlotDoubleClickListener?.invoke(plot)
            return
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

    // Trouver un placement à une position donnée
    private fun findPlacementAt(x: Float, y: Float): PlantPlacement? {
        android.util.Log.d("GardenPlanView", "Recherche de placement au point ($x, $y)")

        // Parcourir tous les placements de toutes les parcelles
        for (plotId in placements.keys) {
            val placementsList = placements[plotId] ?: continue
            android.util.Log.d("GardenPlanView", "Vérification des ${placementsList.size} placements de la parcelle $plotId")

            // Parcourir les placements de la dernière à la première (pour avoir celui du dessus)
            for (i in placementsList.indices.reversed()) {
                val placement = placementsList[i]

                if (placement.perennialId != null) {
                    // C'est une plante vivace, il suffit que le point soit dans le placement
                    if (isPointInPlacement(x, y, placement)) {
                        android.util.Log.d("GardenPlanView", "Trouvé une plante vivace: ${placement.name}")
                        return placement
                    }
                } else if (placement.seedId != null) {
                    // C'est une plante annuelle, vérifier si le point est dans le placement
                    // (maintenant visible quelle que soit la sélection de parcelle)
                    if (isPointInPlacement(x, y, placement)) {
                        android.util.Log.d("GardenPlanView", "Trouvé une plante annuelle: ${placement.name}")
                        return placement
                    }
                } else {
                    // Autre type de placement
                    if (isPointInPlacement(x, y, placement)) {
                        android.util.Log.d("GardenPlanView", "Trouvé un autre type de placement: ${placement.name}")
                        return placement
                    }
                }
            }
        }
        android.util.Log.d("GardenPlanView", "Aucun placement trouvé au point ($x, $y)")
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

                // Coordonnées des trois sommets du triangle
                val ax = -halfWidth
                val cx = 0f
                val cy = -halfHeight

                // Vérifier si le point est dans le triangle en utilisant les coordonnées barycentriques
                val d = (halfHeight - cy) * (ax - cx) + (cx - halfWidth) * (halfHeight - cy)
                val a = ((halfHeight - cy) * (rotatedPoint.x - cx) + (cx - halfWidth) * (rotatedPoint.y - cy)) / d
                val b = ((cy - halfHeight) * (rotatedPoint.x - cx) + (ax - cx) * (rotatedPoint.y - cy)) / d
                val c = 1 - a - b

                a in 0.0..1.0 && b >= 0 && b <= 1 && c >= 0 && c <= 1
            }
        }
    }

    // Vérifier si un point est dans un placement
    private fun isPointInPlacement(x: Float, y: Float, placement: PlantPlacement): Boolean {
        // Obtenir les coordonnées relatifs à la position du placement
        val dx = x - placement.xPosition
        val dy = y - placement.yPosition

        // Si le placement est tourné, appliquer la rotation inverse
        val rotatedPoint = if (placement.rotationDegrees != 0f) {
            val radians = Math.toRadians(-placement.rotationDegrees.toDouble())
            val cos = cos(radians).toFloat()
            val sin = sin(radians).toFloat()

            PointF(
                dx * cos - dy * sin,
                dx * sin + dy * cos
            )
        } else {
            PointF(dx, dy)
        }

        // Pour simplifier, les placements sont toujours représentés par un rectangle ou un cercle
        val halfWidth = placement.widthCm / 2f
        val halfHeight = placement.heightCm / 2f

        // Vérifier le type de forme en priorité
        return when (placement.shapeType) {
            PlacementShape.CIRCLE.storageKey -> {
                // Forme circulaire
                val radius = min(halfWidth, halfHeight)
                rotatedPoint.x * rotatedPoint.x + rotatedPoint.y * rotatedPoint.y <= radius * radius
            }
            PlacementShape.RECTANGLE.storageKey -> {
                // Forme rectangulaire
                rotatedPoint.x >= -halfWidth && rotatedPoint.x <= halfWidth &&
                        rotatedPoint.y >= -halfHeight && rotatedPoint.y <= halfHeight
            }
            PlacementShape.PATH.storageKey -> {
                // Les chemins utilisent un rectangle
                rotatedPoint.x >= -halfWidth && rotatedPoint.x <= halfWidth &&
                        rotatedPoint.y >= -halfHeight && rotatedPoint.y <= halfHeight
            }
            else -> {
                // Par défaut selon le type de plante (pour compatibilité)
                if (placement.seedId != null) {
                    // Annuelle - cercle par défaut
                    val radius = min(halfWidth, halfHeight)
                    rotatedPoint.x * rotatedPoint.x + rotatedPoint.y * rotatedPoint.y <= radius * radius
                } else {
                    // Vivace ou personnalisé - rectangle par défaut
                    rotatedPoint.x >= -halfWidth && rotatedPoint.x <= halfWidth &&
                            rotatedPoint.y >= -halfHeight && rotatedPoint.y <= halfHeight
                }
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

        canvas.withSave {
            // Appliquer les transformations
            canvas.setMatrix(transformMatrix)

            // Dessiner la grille
            drawGrid(canvas)

            // Dessiner les parcelles
            for (plot in plots) {
                drawPlot(canvas, plot)
            }

            // Dessiner d'abord les chemins et vivaces
            val displayPerennials = placements.values.flatten().filter { it.perennialId != null }
            val displayPaths = placements.values.flatten().filter { it.shapeType == PlacementShape.PATH.storageKey }
            
            // Dessiner les chemins en premier
            for (placement in displayPaths) {
                drawPlacement(canvas, placement)
            }
            
            // Dessiner les vivaces
            for (placement in displayPerennials) {
                drawPlacement(canvas, placement)
            }

            // Ensuite les autres placements (annuelles, etc.)
            for (plotId in placements.keys) {
                val placementsList = placements[plotId] ?: continue

                // Dessiner les annuelles (les vivaces ont déjà été dessinées)
                val annuals = placementsList.filter { it.seedId != null && it.perennialId == null }
                for (placement in annuals) {
                    drawPlacement(canvas, placement)
                }
                
                // Autres types de placements (ni vivaces, ni annuelles, ni chemins)
                val otherPlacements = placementsList.filter { 
                    it.seedId == null && 
                    it.perennialId == null && 
                    it.shapeType != PlacementShape.PATH.storageKey 
                }
                for (placement in otherPlacements) {
                    drawPlacement(canvas, placement)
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

    // Dessiner un placement de plante
    private fun drawPlacement(canvas: Canvas, placement: PlantPlacement) {
        android.util.Log.d("GardenPlanView", "Dessin du placement ${placement.id}: ${placement.name} à (${placement.xPosition}, ${placement.yPosition})")

        // Déterminer la couleur du placement
        val isAnnual = placement.seedId != null
        val isPerennial = placement.perennialId != null
        val isPath = placement.shapeType == PlacementShape.PATH.storageKey

        val placementColor = when {
            isAnnual -> ContextCompat.getColor(context, R.color.annual_plant_color)
            isPerennial -> ContextCompat.getColor(context, R.color.perennial_plant_color)
            isPath -> determinePathColor(placement.pathTexture)
            else -> ContextCompat.getColor(context, com.google.android.material.R.color.design_default_color_secondary)
        }

        // Configurer les pinceaux
        placementFillPaint.color = placementColor
        placementStrokePaint.color = getDarkerColor(placementColor)

        // Position et dimensions
        val cx = placement.xPosition
        val cy = placement.yPosition
        val halfWidth = placement.widthCm / 2f
        val halfHeight = placement.heightCm / 2f

        canvas.withSave {
            // Translater et pivoter
            canvas.translate(cx, cy)
            canvas.rotate(placement.rotationDegrees)

            // Dessiner selon la forme définie et le type de plante
            when {
                // Chemins - priorité absolue sur toutes les autres configurations
                isPath -> {
                    // Créer un rectangle pour le chemin
                    val rect = RectF(-halfWidth, -halfHeight, halfWidth, halfHeight)

                    if (placement.completed) {
                        canvas.drawRect(rect, completedPlacementPaint)
                    } else {
                        // Appliquer la texture du chemin
                        drawPathWithTexture(canvas, rect, placement.pathTexture, placementFillPaint, placementStrokePaint)
                    }
                    
                    android.util.Log.d("GardenPlanView", "Dessiné un chemin avec texture ${placement.pathTexture}, dimensions: ${halfWidth*2}x${halfHeight*2}")
                }
                
                // Annuelles - priorité basée sur le type de plante
                isAnnual -> {
                    // Vérifier si une forme spécifique est définie pour cette annuelle
                    if (placement.shapeType == PlacementShape.RECTANGLE.storageKey) {
                        // Rectangle pour annuelle
                        val rect = RectF(-halfWidth, -halfHeight, halfWidth, halfHeight)
                        
                        if (placement.completed) {
                            canvas.drawRect(rect, completedPlacementPaint)
                        } else {
                            canvas.drawRect(rect, placementFillPaint)
                            canvas.drawRect(rect, placementStrokePaint)
                        }
                        
                        android.util.Log.d("GardenPlanView", "Dessiné un rectangle pour plante annuelle, dimensions: ${halfWidth*2}x${halfHeight*2}")
                    } else {
                        // Cercle par défaut pour annuelle
                        val radius = min(halfWidth, halfHeight)

                        if (placement.completed) {
                            canvas.drawCircle(0f, 0f, radius, completedPlacementPaint)
                        } else {
                            canvas.drawCircle(0f, 0f, radius, placementFillPaint)
                            canvas.drawCircle(0f, 0f, radius, placementStrokePaint)
                        }

                        android.util.Log.d("GardenPlanView", "Dessiné un cercle pour plante annuelle, radius: $radius")
                    }
                }
                
                // Vivaces - dessiner selon la forme spécifiée
                isPerennial -> {
                    // Double épaisseur du trait et couleur plus intense pour les vivaces
                    val perennialStrokePaint = Paint(placementStrokePaint)
                    perennialStrokePaint.strokeWidth = 4f
                    perennialStrokePaint.color = ContextCompat.getColor(context, R.color.perennial_plant_stroke)
                    perennialStrokePaint.style = Paint.Style.STROKE // Style de trait (contour uniquement)
                    
                    // Créer un pinceau pour le remplissage semi-transparent des vivaces
                    val perennialFillPaint = Paint()
                    perennialFillPaint.style = Paint.Style.FILL
                    val fillColor = ContextCompat.getColor(context, R.color.perennial_plant_fill)
                    val alpha = context.resources.getInteger(R.integer.perennial_plant_fill_alpha)
                    perennialFillPaint.color = Color.argb(alpha, Color.red(fillColor), Color.green(fillColor), Color.blue(fillColor))
                    perennialFillPaint.isAntiAlias = true
                    
                    if (placement.shapeType == PlacementShape.RECTANGLE.storageKey) {
                        // Rectangle pour vivace
                        val rect = RectF(-halfWidth, -halfHeight, halfWidth, halfHeight)
                        
                        if (placement.completed) {
                            canvas.drawRect(rect, completedPlacementPaint)
                        } else {
                            // Pour les vivaces, on dessine d'abord le remplissage semi-transparent
                            canvas.drawRect(rect, perennialFillPaint)
                            // Puis le contour à 100% d'opacité
                            canvas.drawRect(rect, perennialStrokePaint)
                        }
                        
                        android.util.Log.d("GardenPlanView", "Dessiné un rectangle pour plante vivace, dimensions: ${halfWidth*2}x${halfHeight*2}")
                    } else {
                        // Cercle par défaut pour vivace
                        val diameter = min(placement.widthCm, placement.heightCm)
                        val radius = diameter / 2f
                        
                        if (placement.completed) {
                            canvas.drawCircle(0f, 0f, radius, completedPlacementPaint)
                        } else {
                            // Pour les vivaces, on dessine d'abord le remplissage semi-transparent
                            canvas.drawCircle(0f, 0f, radius, perennialFillPaint)
                            // Puis le contour à 100% d'opacité
                            canvas.drawCircle(0f, 0f, radius, perennialStrokePaint)
                        }
                        
                        android.util.Log.d("GardenPlanView", "Dessiné un cercle pour plante vivace, diamètre: $diameter")
                    }
                }
                
                // Autres types - dessiner un rectangle simple par défaut
                else -> {
                    val rect = RectF(-halfWidth, -halfHeight, halfWidth, halfHeight)

                    if (placement.completed) {
                        canvas.drawRect(rect, completedPlacementPaint)
                    } else {
                        canvas.drawRect(rect, placementFillPaint)
                        canvas.drawRect(rect, placementStrokePaint)
                    }
                    
                    android.util.Log.d("GardenPlanView", "Dessiné un rectangle pour autre type, dimensions: ${halfWidth*2}x${halfHeight*2}")
                }
            }

            // Afficher le nom de la plante pour tous les types
            val textColor = getContrastColor(placementColor)
            textPaint.color = textColor
            
            if (isPerennial) {
                // Ne plus afficher le nom des plantes vivaces
                android.util.Log.d("GardenPlanView", "Nom non affiché pour la plante vivace: ${placement.name}")
                // Réinitialiser pour ne pas affecter les autres textes
                textPaint.isFakeBoldText = false
                textPaint.textSize = 30f
            } else if (isPath) {
                // Afficher le nom du chemin avec un texte plus petit
                textPaint.textSize = 24f
                canvas.drawText(placement.name, 0f, 0f, textPaint)
                android.util.Log.d("GardenPlanView", "Dessiné le texte pour le chemin: ${placement.name}")
            } else if (isAnnual) {
                // Plantes annuelles: texte normal
                textPaint.textSize = 30f
                canvas.drawText(placement.name, 0f, 0f, textPaint)
                android.util.Log.d("GardenPlanView", "Dessiné le texte pour la plante annuelle: ${placement.name}")
            } else {
                // Autres types: texte normal
                textPaint.textSize = 30f
                canvas.drawText(placement.name, 0f, 0f, textPaint)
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
    
    // Déterminer la couleur pour un chemin en fonction de sa texture
    private fun determinePathColor(textureKey: String?): Int {
        return when (textureKey) {
            PathTexture.CONCRETE.storageKey -> ContextCompat.getColor(context, R.color.path_concrete)
            PathTexture.WOOD_CHIPS.storageKey -> ContextCompat.getColor(context, R.color.path_wood_chips)
            PathTexture.STRAW.storageKey -> ContextCompat.getColor(context, R.color.path_straw)
            PathTexture.STEPPING_STONES.storageKey -> ContextCompat.getColor(context, R.color.path_stepping_stones)
            PathTexture.GRAVEL.storageKey -> ContextCompat.getColor(context, R.color.path_gravel)
            PathTexture.MULCH.storageKey -> ContextCompat.getColor(context, R.color.path_mulch)
            else -> ContextCompat.getColor(context, R.color.path_default)
        }
    }
    
    // Dessiner un chemin avec sa texture
    private fun drawPathWithTexture(canvas: Canvas, rect: RectF, textureKey: String?, fillPaint: Paint, strokePaint: Paint) {
        // D'abord dessiner le fond
        canvas.drawRect(rect, fillPaint)
        canvas.drawRect(rect, strokePaint)
        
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

    // Gestion des événements tactiles
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val planPoint = transformTouch(event.x, event.y)

        // Gérer le drag en mode édition
        if (editorMode == EditorMode.EDIT) {
            when (event.action) {
                MotionEvent.ACTION_MOVE -> {
                    // Déplacement d'une parcelle ou d'un placement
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

                    currentDragPlacementId?.let { placementId ->
                        val deltaX = planPoint.x - lastDragX
                        val deltaY = planPoint.y - lastDragY
                        
                        android.util.Log.d("GardenPlanView", "Déplacement d'un élément, id=$placementId, delta=($deltaX, $deltaY)")

                        // Trouver le placement
                        var foundPlacement: PlantPlacement? = null
                        var plotId: Int? = null

                        for ((pId, placementsList) in placements) {
                            val placement = placementsList.find { it.id == placementId }
                            if (placement != null) {
                                foundPlacement = placement
                                plotId = pId
                                android.util.Log.d("GardenPlanView", "Placement trouvé: ${placement.name}, type=${if (placement.perennialId != null) "vivace" else if (placement.shapeType == PlacementShape.PATH.storageKey) "chemin" else "annuelle"}")
                                break
                            }
                        }

                        if (foundPlacement != null && plotId != null) {
                            // Mettre à jour la position temporairement
                            val updatedPlacement = foundPlacement.copy(
                                xPosition = foundPlacement.xPosition + deltaX,
                                yPosition = foundPlacement.yPosition + deltaY
                            )
                            
                            android.util.Log.d("GardenPlanView", "Mise à jour de la position: ${foundPlacement.xPosition},${foundPlacement.yPosition} -> ${updatedPlacement.xPosition},${updatedPlacement.yPosition}")

                            // Remplacer temporairement dans la liste
                            val mutablePlacements = placements.toMutableMap()
                            val placementsList = mutablePlacements[plotId]?.toMutableList() ?: mutableListOf()
                            val placementIndex = placementsList.indexOf(foundPlacement)

                            if (placementIndex >= 0) {
                                placementsList[placementIndex] = updatedPlacement
                                mutablePlacements[plotId] = placementsList
                                setPlacements(mutablePlacements)
                                android.util.Log.d("GardenPlanView", "Position mise à jour dans le modèle de vue")
                            } else {
                                android.util.Log.e("GardenPlanView", "Impossible de trouver l'index du placement dans la liste")
                            }
                        }

                        lastDragX = planPoint.x
                        lastDragY = planPoint.y
                        return true
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // Fin du déplacement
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

                    if (currentDragPlacementId != null) {
                        val placementId = currentDragPlacementId!!
                        android.util.Log.d("GardenPlanView", "Fin du drag pour l'élément id=$placementId")
                        currentDragPlacementId = null

                        // Trouver le placement
                        for ((_, placementsList) in placements) {
                            val placement = placementsList.find { it.id == placementId }
                            if (placement != null) {
                                android.util.Log.d("GardenPlanView", "Position finale de l'élément: (${placement.xPosition}, ${placement.yPosition})")
                                // Appeler le listener pour enregistrer le déplacement
                                onPlacementDropListener?.invoke(placement, placement.xPosition,
                                    placement.yPosition)
                                android.util.Log.d("GardenPlanView", "Notification de déplacement envoyée au listener")
                                break
                            }
                        }
                        return true
                    }
                }
            }
        }

        // Gérer le zoom et le pan
        scaleGestureDetector.onTouchEvent(event)
        // Laisser le gestureDetector traiter l'événement, même dans le mode édition
        // (pour permettre la détection des double-clics)
        val result = gestureDetector.onTouchEvent(event)
        return result || super.onTouchEvent(event)
    }
}