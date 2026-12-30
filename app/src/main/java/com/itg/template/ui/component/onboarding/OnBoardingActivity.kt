package com.itg.template.ui.component.onboarding

import android.os.Build
import androidx.activity.viewModels
import androidx.core.view.doOnNextLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.CompositePageTransformer
import androidx.viewpager2.widget.MarginPageTransformer
import androidx.viewpager2.widget.ViewPager2
import com.ads.module.ads.ERainAd
import com.itg.template.R
import com.itg.template.ads.AdRemoteConfig
import com.itg.template.ads.AdsManager
import com.itg.template.ads.RemoteConfigUtils
import com.itg.template.ads.native_confirm_uninstall
import com.itg.template.ads.native_onboarding_fullscreen_1_3
import com.itg.template.ads.native_onboarding_fullscreen_2_3
import com.itg.template.data.event.EventTracking
import com.itg.template.databinding.ActivityOnboardingBinding
import com.itg.template.ui.bases.BaseActivity
import com.itg.template.ui.bases.ext.isNetwork
import com.itg.template.ui.component.onboarding.adapter.OnboardingAdapter
import com.itg.template.ui.component.onboarding.model.OnboardingItem
import com.itg.template.ui.component.onboarding.viewmodel.OnboardingViewModel
import com.itg.template.ui.component.uninstall.ShortcutManager
import com.itg.template.utils.ITGTrackingHelper
import com.itg.template.utils.Routes
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.abs

@AndroidEntryPoint
class OnBoardingActivity : BaseActivity<ActivityOnboardingBinding>() {

    override val shouldShowNavigationBars = RemoteConfigUtils.getOnShowNavigationButton()

    override fun getLayoutActivity(): Int = R.layout.activity_onboarding

    private val onboardingViewModel by viewModels<OnboardingViewModel>()
    private lateinit var onboardingAdapter: OnboardingAdapter
    private val onboardingItems = mutableListOf<OnboardingItem>()
    private var isFullFailed = false
    private var lastEvent: String? = null

    override fun initViews() {
        AdsManager.nativeAdOnBoardingFullLive.value = null // never show the ad of a previous opening
        initPage()
        initOnboardingItems()
        applyUninstallWidgetShortcutsFromRemoteConfig()

        mBinding.root.postDelayed({
            AdsManager.loadNativeOnboarding4(
                this,
                appSharedPref.firstOnBoarding,
                R.layout.layout_native_onboarding
            )
            AdsManager.loadNativeOnboardingFull(
                this,
                appSharedPref.firstOnBoarding,
                R.layout.layout_native_onboarding_full_new
            ) { ad -> if (ad == null) runOnUiThread { onFullFailed() } }

            AdsManager.loadInterOnboarding(this)

        }, 100L)
    }

    private fun applyUninstallWidgetShortcutsFromRemoteConfig() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        if (ERainAd.getInstance().getShouldDisplayWidgetUninstall(
                RemoteConfigUtils.getOnEnableUninstallWidget())) {
            ShortcutManager.initShortCut(this@OnBoardingActivity)
        }
    }

    override fun observerData() {
        super.observerData()
        onboardingViewModel.isNeedNextPage.observe(this) {
            val currentPosition = mBinding.viewPager.currentItem
            if (currentPosition < onboardingAdapter.itemCount - 1) {
                mBinding.viewPager.currentItem = currentPosition + 1
            } else startNextActivity()
        }
    }

    private fun initPage() {
        onboardingAdapter = OnboardingAdapter(supportFragmentManager, lifecycle)
        mBinding.viewPager.adapter = onboardingAdapter
        mBinding.viewPager.clipToPadding = false
        mBinding.viewPager.clipChildren = false
        mBinding.viewPager.offscreenPageLimit = 4
        mBinding.viewPager.getChildAt(0).overScrollMode = RecyclerView.OVER_SCROLL_ALWAYS
        val compositePageTransformer = CompositePageTransformer()
        compositePageTransformer.addTransformer(MarginPageTransformer(100))
        compositePageTransformer.addTransformer { view, position ->
            val r = 1 - abs(position)
            view.scaleY = 0.8f + r * 0.2f
            val absPosition = abs(position)
            view.alpha = 1.0f - (1.0f - 0.3f) * absPosition
        }
        mBinding.viewPager.setPageTransformer(compositePageTransformer)

        mBinding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                trackPage(position)
            }

            override fun onPageScrollStateChanged(state: Int) {
                if (state == ViewPager2.SCROLL_STATE_IDLE) mBinding.viewPager.post { removeFailedFullPage() }
            }
        })
    }

    private fun trackPage(position: Int) {
        val event = onboardingAdapter.getItem(position)?.event ?: return
        if (event == lastEvent) return // same page, only its position changed
        lastEvent = event
        ITGTrackingHelper.logEvent(event, null)
    }

    private fun onFullFailed() {
        isFullFailed = true
        removeFailedFullPage()
    }

    /** Waits for the pager to stop moving; called again when it becomes idle. */
    private fun removeFailedFullPage() {
        val viewPager = mBinding.viewPager
        if (!isFullFailed || isDestroyed || viewPager.scrollState != ViewPager2.SCROLL_STATE_IDLE) return
        val currentPosition = viewPager.currentItem
        val removedPosition = onboardingAdapter.removeFullPage()
        if (removedPosition == -1) return
        // The next page keeps its faded, shifted look until the transformer runs again.
        viewPager.doOnNextLayout { viewPager.requestTransform() }
        if (removedPosition == currentPosition) trackPage(currentPosition)
    }

    private fun initOnboardingItems() {
        onboardingItems.clear()
        onboardingItems.add(
            OnboardingItem(
                title = R.string.onboarding_title_1,
                description = R.string.onboarding_title_1,
                textButton = R.string.next,
                imageResId = R.mipmap.ic_launcher,
                positionIndicator = 0,
                isHasNativeOnPage1 = true,
                event = EventTracking.ONBOARDING_FIRST
            )
        )
        onboardingItems.add(
            OnboardingItem(
                title = R.string.onboarding_title_2,
                description = R.string.onboarding_title_2,
                textButton = R.string.next,
                imageResId = R.mipmap.ic_launcher,
                positionIndicator = 1,
                event = EventTracking.ONBOARDING_SECOND
            )
        )

        val fullConfig =
            if (appSharedPref.firstOnBoarding) AdRemoteConfig.native_onboarding_fullscreen_1_3
            else AdRemoteConfig.native_onboarding_fullscreen_2_3
        if (isNetwork(this@OnBoardingActivity) && fullConfig.isEnable
            && ERainAd.getInstance().getShouldDisplayNativeOnboardingFull1(fullConfig.enableUaCheck))
            onboardingItems.add(
                OnboardingItem(
                    isHasNativeFull = true,
                    event = EventTracking.ONBOARDING_FULL1
                )
            )

        onboardingItems.add(
            OnboardingItem(
                title = R.string.onboarding_title_3,
                description = R.string.onboarding_title_3,
                textButton = R.string.next,
                imageResId = R.mipmap.ic_launcher,
                positionIndicator = 2,
                event = EventTracking.ONBOARDING_THIRD
            )
        )

        onboardingItems.add(
            OnboardingItem(
                title = R.string.onboarding_title_4,
                description = R.string.onboarding_title_4,
                textButton = R.string.next,
                imageResId = R.mipmap.ic_launcher,
                positionIndicator = 3,
                isHasNativeOnPage4 = true,
                event = EventTracking.ONBOARDING_4th
            )
        )
        onboardingAdapter.submitData(onboardingItems)
    }

    private fun startNextActivity() {
        appSharedPref.firstOnBoarding = false
        AdsManager.showInterOnboarding(this) {
            Routes.startMainActivity(this)
            finish()
        }
    }

    override fun onBackPressed() {
        // block back press on onboarding
    }
}
