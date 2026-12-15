package com.example.myapplication.expense.debug

import com.example.myapplication.expense.data.service.DemoMerchantPreset
import com.example.myapplication.expense.data.service.DemoSampleKind

/**
 * Release build disables the debug notification simulator by default.
 */
object DemoFeatureConfig {
    const val IS_DEMO_SIMULATOR_AVAILABLE: Boolean = false

    val availableSamples: List<DemoSampleKind> = emptyList()

    val availableMerchantPresets: List<DemoMerchantPreset> = emptyList()
}
