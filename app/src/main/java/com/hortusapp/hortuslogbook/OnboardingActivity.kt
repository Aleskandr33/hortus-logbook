package com.hortusapp.hortuslogbook

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.hortusapp.hortuslogbook.databinding.ActivityOnboardingBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding
    @Inject lateinit var settingsManager: SettingsManager
    private lateinit var adapter: OnboardingPagerAdapter
    private val indicators = ArrayList<View>()

    private val pages = listOf(
        OnboardingPage(
            R.drawable.onboarding1,
            R.string.onboarding_title_1,
            R.string.onboarding_description_1
        ),
        OnboardingPage(
            R.drawable.onboarding2,
            R.string.onboarding_title_2,
            R.string.onboarding_description_2
        ),
        OnboardingPage(
            R.drawable.onboarding3,
            R.string.onboarding_title_3,
            R.string.onboarding_description_3
        ),
        OnboardingPage(
            R.drawable.onboarding4,
            R.string.onboarding_title_4,
            R.string.onboarding_description_4
        )
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Gérer les insets pour le contenu (boutons en bas, skip en haut)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(top = insets.top, bottom = insets.bottom)
            WindowInsetsCompat.CONSUMED
        }

        setupViewPager()
        setupCustomIndicators()
        setupButtons()
    }

    private fun setupViewPager() {
        adapter = OnboardingPagerAdapter(pages)
        binding.viewPager.adapter = adapter

        // Mettre à jour l'état des boutons lors du défilement
        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateButtonsForPosition(position)
                updateIndicators(position)
            }
        })
    }

    private fun setupCustomIndicators() {
        val indicatorContainer = binding.indicatorContainer.root.findViewById<LinearLayout>(R.id.indicatorContainer)

        val layoutParams = LinearLayout.LayoutParams(
            resources.getDimensionPixelSize(R.dimen.indicator_width),
            resources.getDimensionPixelSize(R.dimen.indicator_height)
        ).apply {
            marginStart = resources.getDimensionPixelSize(R.dimen.indicator_margin)
            marginEnd = resources.getDimensionPixelSize(R.dimen.indicator_margin)
        }

        for (i in pages.indices) {
            val indicator = View(this)
            indicator.layoutParams = layoutParams
            indicator.setBackgroundResource(
                if (i == 0) R.drawable.tab_indicator_selected
                else R.drawable.tab_indicator_default
            )
            indicatorContainer.addView(indicator)
            indicators.add(indicator)
        }
    }

    private fun updateIndicators(position: Int) {
        for (i in indicators.indices) {
            indicators[i].setBackgroundResource(
                if (i == position) R.drawable.tab_indicator_selected
                else R.drawable.tab_indicator_default
            )
        }
    }

    private fun updateButtonsForPosition(position: Int) {
        val isLastPage = position == pages.size - 1

        binding.buttonNext.visibility = if (isLastPage) View.GONE else View.VISIBLE
        binding.buttonGetStarted.visibility = if (isLastPage) View.VISIBLE else View.GONE
        binding.buttonSkip.visibility = if (isLastPage) View.GONE else View.VISIBLE

        binding.indicatorContainer.root.visibility = View.VISIBLE
    }

    private fun setupButtons() {
        updateButtonsForPosition(0)

        binding.buttonNext.setOnClickListener {
            val currentItem = binding.viewPager.currentItem
            if (currentItem < pages.size - 1) {
                binding.viewPager.setCurrentItem(currentItem + 1, true)
            }
        }

        binding.buttonSkip.setOnClickListener {
            finishOnboarding()
        }

        binding.buttonGetStarted.setOnClickListener {
            finishOnboarding()
        }
    }

    private fun finishOnboarding() {
        lifecycleScope.launch {
            settingsManager.setOnboardingCompleted(true)
            startMainActivity()
        }
    }

    private fun startMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finish()
    }

    data class OnboardingPage(
        val imageResId: Int,
        val titleResId: Int,
        val descriptionResId: Int
    )

    inner class OnboardingPagerAdapter(private val pages: List<OnboardingPage>) :
        RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private val typeFirstPage = 0
        private val typeStandardPage = 1


        override fun getItemViewType(position: Int): Int {
            return if (position == 0) typeFirstPage else typeStandardPage
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            return when (viewType) {
                typeFirstPage -> {
                    val view = layoutInflater.inflate(R.layout.item_onboarding_first_page, parent, false)
                    FirstPageViewHolder(view)
                }
                else -> {
                    val view = layoutInflater.inflate(R.layout.item_onboarding_page, parent, false)
                    StandardPageViewHolder(view)
                }
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val page = pages[position]
            when (holder) {
                is FirstPageViewHolder -> {
                    holder.imageView.setImageResource(page.imageResId)
                    holder.titleView.setText(page.titleResId)
                    holder.descriptionView.setText(page.descriptionResId)
                }
                is StandardPageViewHolder -> {
                    holder.imageView.setImageResource(page.imageResId)
                    holder.descriptionView.setText(page.descriptionResId)
                    // Le titre n'est pas affiché ici
                }
            }
        }

        override fun getItemCount(): Int = pages.size

        // ViewHolder pour la première page avec titre
        inner class FirstPageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val imageView: ImageView = itemView.findViewById(R.id.imageOnboarding)
            val titleView: TextView = itemView.findViewById(R.id.textTitle)
            val descriptionView: TextView = itemView.findViewById(R.id.textDescription)
        }

        // ViewHolder pour les pages standard sans titre
        inner class StandardPageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val imageView: ImageView = itemView.findViewById(R.id.imageOnboarding)
            val descriptionView: TextView = itemView.findViewById(R.id.textDescription)
        }
    }
}