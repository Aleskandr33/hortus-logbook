package com.hortusapp.hortuslogbook

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter

class LegendPagerAdapter(fragmentActivity: FragmentActivity) : FragmentStateAdapter(fragmentActivity) {
    
    private val annualFragment = LegendTabFragment.newInstance(LegendTabFragment.PlantType.ANNUAL)
    private val perennialFragment = LegendTabFragment.newInstance(LegendTabFragment.PlantType.PERENNIAL)
    
    override fun getItemCount(): Int = 2
    
    override fun createFragment(position: Int): Fragment {
        return when (position) {
            0 -> annualFragment
            1 -> perennialFragment
            else -> throw IllegalArgumentException("Invalid position: $position")
        }
    }
    
    fun getAnnualFragment(): LegendTabFragment = annualFragment
    fun getPerennialFragment(): LegendTabFragment = perennialFragment
}