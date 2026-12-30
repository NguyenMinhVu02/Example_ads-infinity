package com.itg.template.ui.component.onboarding.adapter

import android.annotation.SuppressLint
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.itg.template.ui.component.onboarding.model.OnboardingItem

class OnboardingAdapter(
    manager: FragmentManager,
    lifecycle: Lifecycle
) : FragmentStateAdapter(manager, lifecycle) {

    private val items = mutableListOf<OnboardingItem>()

    @SuppressLint("NotifyDataSetChanged")
    fun submitData(items: List<OnboardingItem>) {
        this.items.clear()
        this.items.addAll(items)
        notifyDataSetChanged()
    }

    fun getItem(position: Int): OnboardingItem? = items.getOrNull(position)

    /** Removes the Full page and returns its old position, or -1 when there is none. */
    fun removeFullPage(): Int {
        val index = items.indexOfFirst { it.isHasNativeFull }
        if (index != -1) {
            items.removeAt(index)
            notifyItemRemoved(index)
        }
        return index
    }

    override fun getItemCount(): Int = items.size

    // Ids follow the page, not its position, so removing a page keeps the others intact.
    override fun getItemId(position: Int): Long = items[position].hashCode().toLong()

    override fun containsItem(itemId: Long): Boolean = items.any { it.hashCode().toLong() == itemId }

    override fun createFragment(position: Int): Fragment {
        return OnboardingPageFragment.newInstance(items[position])
    }
}