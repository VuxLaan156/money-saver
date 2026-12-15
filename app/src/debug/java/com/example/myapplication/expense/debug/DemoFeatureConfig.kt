package com.example.myapplication.expense.debug

import com.example.myapplication.expense.data.service.DemoMerchantPreset
import com.example.myapplication.expense.data.service.DemoSampleKind

/**
 * Debug-only availability flag and synthetic demo presets (T015).
 */
object DemoFeatureConfig {
    const val IS_DEMO_SIMULATOR_AVAILABLE: Boolean = true

    val availableSamples: List<DemoSampleKind> = listOf(
        DemoSampleKind.EXPENSE,
        DemoSampleKind.INCOME,
        DemoSampleKind.INVALID,
    )

    val availableMerchantPresets: List<DemoMerchantPreset> = DemoMerchantPreset.entries
}
