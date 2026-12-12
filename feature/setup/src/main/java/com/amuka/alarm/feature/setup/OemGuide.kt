package com.amuka.alarm.feature.setup

import androidx.annotation.StringRes

/**
 * Per-manufacturer autostart/battery instructions (T-0903, REQ-102).
 * Transsion brands (Tecno, Infinix, itel) share the same paths. Pure function
 * so guide coverage stays unit-tested; steps are string-resource IDs resolved
 * by the UI layer.
 */
object OemGuide {

    data class Guide(val vendor: String, @param:StringRes val steps: List<Int>)

    fun guideFor(manufacturer: String, brand: String): Guide {
        val key = "$manufacturer $brand".lowercase()
        return when {
            "tecno" in key -> Guide(
                "Tecno",
                listOf(
                    R.string.oem_step_phone_master_toolbox,
                    R.string.oem_step_battery_management,
                    R.string.oem_step_lock_padlock,
                ),
            )

            "infinix" in key -> Guide(
                "Infinix",
                listOf(
                    R.string.oem_step_phone_master_toolbox,
                    R.string.oem_step_battery_management,
                    R.string.oem_step_lock_recent,
                ),
            )

            "itel" in key -> Guide(
                "itel",
                listOf(
                    R.string.oem_step_phone_master_autostart,
                    R.string.oem_step_battery_management,
                    R.string.oem_step_lock_recent,
                ),
            )

            "xiaomi" in key || "redmi" in key || "poco" in key -> Guide(
                "Xiaomi",
                listOf(
                    R.string.oem_step_miui_autostart,
                    R.string.oem_step_miui_battery_saver,
                    R.string.oem_step_miui_security,
                ),
            )

            "samsung" in key -> Guide(
                "Samsung",
                listOf(
                    R.string.oem_step_samsung_sleeping,
                    R.string.oem_step_samsung_battery,
                ),
            )

            else -> Guide(
                "Android",
                listOf(
                    R.string.oem_step_generic_battery,
                    R.string.oem_step_generic_saver,
                ),
            )
        }
    }
}
