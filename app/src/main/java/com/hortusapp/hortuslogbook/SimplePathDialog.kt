package com.hortusapp.hortuslogbook

import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import com.hortusapp.hortuslogbook.constants.PathTexture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Une version simplifiée du dialogue d'ajout de chemin qui utilise AlertDialog.
 * Cette implémentation alternative vise à résoudre les problèmes potentiels avec BottomSheetDialog.
 */
class SimplePathDialog(
    private val context: Context,
    private val planId: Int,
    private val xPosition: Float = 0f,
    private val yPosition: Float = 0f,
    private val onDismissListener: (() -> Unit)? = null
) {
    // Fonction pour afficher le dialogue
    fun show() {
        try {
            Log.d("SimplePathDialog", "Création du dialogue")
            
            // S'assurer que le contexte est une activité
            val activity = context as? AppCompatActivity
            if (activity == null) {
                Log.e("SimplePathDialog", "Le contexte n'est pas une AppCompatActivity")
                return
            }
            
            // Récupérer le ViewModel
            val viewModel = try {
                ViewModelProvider(activity)[GardenPlanViewModel::class.java]
            } catch (e: Exception) {
                Log.e("SimplePathDialog", "Erreur lors de la récupération du ViewModel: ${e.message}", e)
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                return
            }
            
            // Créer la vue du dialogue
            val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_add_path, null)
            
            // Récupérer les références aux vues
            val widthInput = dialogView.findViewById<TextInputEditText>(R.id.edit_width)
            val lengthInput = dialogView.findViewById<TextInputEditText>(R.id.edit_length)
            val rotationInput = dialogView.findViewById<TextInputEditText>(R.id.edit_rotation)
            
            // Valeurs par défaut
            widthInput.setText("50")
            lengthInput.setText("100")
            rotationInput.setText("0")
            
            // Couleur par défaut - on utilise la couleur par défaut des chemins
            val selectedColor = context.getColor(R.color.plot_default_color)

            
            // Supprimer les boutons Cancel et Save du layout (ils seront remplacés par ceux du AlertDialog)
            val saveButton = dialogView.findViewById<android.widget.Button>(R.id.btn_save)
            val cancelButton = dialogView.findViewById<android.widget.Button>(R.id.btn_cancel)
            saveButton.visibility = android.view.View.GONE
            cancelButton.visibility = android.view.View.GONE
            
            // Créer le dialogue
            val builder = AlertDialog.Builder(context)
                .setTitle(R.string.add_path)
                .setView(dialogView)
                .setPositiveButton(R.string.save) { dialog, _ ->
                    try {
                        // Récupérer les valeurs
                        val name = context.getString(R.string.default_path_name)
                        
                        val width = widthInput.text.toString().toIntOrNull() ?: 50
                        val length = lengthInput.text.toString().toIntOrNull() ?: 100
                        val rotation = rotationInput.text.toString().toFloatOrNull() ?: 0f
                        
                        // Utiliser la couleur sélectionnée au lieu d'une texture
                        // On utilise CONCRETE comme valeur de texture par défaut, la couleur sera utilisée pour l'affichage
                        val textureType = PathTexture.CONCRETE
                        
                        // Fermer le dialogue immédiatement
                        dialog.dismiss()
                        
                        // Lancer le processus de sauvegarde en arrière-plan
                        savePath(activity, viewModel, name, width, length, rotation, textureType, selectedColor)
                    } catch (e: Exception) {
                        Log.e("SimplePathDialog", "Erreur lors de la récupération des valeurs: ${e.message}", e)
                        dialog.dismiss()
                    }
                }
                .setNegativeButton(R.string.cancel) { dialog, _ ->
                    dialog.dismiss()
                }
            
            // Afficher le dialogue
            val dialog = builder.create()
            dialog.setOnDismissListener {
                onDismissListener?.invoke()
            }
            
            Log.d("SimplePathDialog", "Affichage du dialogue")
            dialog.show()
            
        } catch (e: Exception) {
            Log.e("SimplePathDialog", "Erreur lors de la création du dialogue: ${e.message}", e)
            onDismissListener?.invoke()
        }
    }
    
    // Sauvegarde du chemin en arrière-plan
    private fun savePath(
        activity: AppCompatActivity,
        viewModel: GardenPlanViewModel,
        name: String,
        width: Int,
        length: Int,
        rotation: Float,
        texture: PathTexture,
        color: Int
    ) {
        activity.lifecycleScope.launch {
            try {
                // Afficher un message de progression
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, context.getString(R.string.saving), Toast.LENGTH_SHORT).show()
                }
                
                // Créer le chemin en arrière-plan
                withContext(Dispatchers.IO) {
                    try {
                        Log.d("SimplePathDialog", "Création d'un chemin à la position ($xPosition, $yPosition)")
                        
                        // Utiliser la méthode du ViewModel pour créer l'élément de chemin
                        val pathId = viewModel.createPathElement(
                            name = name,
                            xPosition = xPosition,
                            yPosition = yPosition,
                            widthCm = width,
                            heightCm = length,
                            rotationDegrees = rotation,
                            pathTexture = texture.storageKey,
                            color = color
                        )
                        
                        Log.d("SimplePathDialog", "Chemin créé avec succès, ID: $pathId")
                        
                        // Forcer un rafraîchissement
                        viewModel.forceRefresh()
                        
                        // Afficher un message de confirmation
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.path_created_successfully),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } catch (e: Exception) {
                        Log.e("SimplePathDialog", "Erreur lors de la création du chemin: ${e.message}", e)
                        
                        // Afficher un message d'erreur
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.error_creating_path) + ": ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("SimplePathDialog", "Erreur lors de la sauvegarde: ${e.message}", e)
            }
        }
    }
}