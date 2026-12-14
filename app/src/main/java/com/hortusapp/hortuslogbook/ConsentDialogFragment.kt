package com.hortusapp.hortuslogbook

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hortusapp.hortuslogbook.databinding.DialogConsentBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Boîte de dialogue pour gérer les paramètres de confidentialité et de consentement.
 */
@AndroidEntryPoint
class ConsentDialogFragment : DialogFragment() {
    private var _binding: DialogConsentBinding? = null
    private val binding get() = _binding!!
    @Inject lateinit var consentManager: ConsentManager

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        _binding = DialogConsentBinding.inflate(layoutInflater)

        // Initialiser le switch avec la valeur actuelle
        lifecycleScope.launch {
            binding.switchAnalytics.isChecked = consentManager.analyticsConsent.first()
        }

        // Créer la boîte de dialogue
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.consent_dialog_title)
            .setView(binding.root)
            .setPositiveButton(R.string.consent_continue) { _, _ ->
                // Sauvegarder les préférences
                lifecycleScope.launch {
                    consentManager.updateAnalyticsConsent(binding.switchAnalytics.isChecked)
                }
                dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "ConsentDialogFragment"

        /**
         * Vérifier si la boîte de dialogue de consentement doit être affichée.
         * @return true si l'utilisateur n'a encore jamais validé ses choix
         */
        fun shouldShowConsentDialog(consentManager: ConsentManager): Boolean {
            return kotlinx.coroutines.runBlocking {
                !consentManager.hasAnswered.first()
            }
        }

        fun newInstance(): ConsentDialogFragment {
            return ConsentDialogFragment()
        }
    }
}