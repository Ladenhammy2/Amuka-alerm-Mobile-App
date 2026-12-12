package com.amuka.alarm.feature.setup

/**
 * Per-manufacturer autostart/battery instructions (T-0903, REQ-102).
 * Transsion brands (Tecno, Infinix, itel) share the same paths. Pure function
 * so guide coverage stays unit-tested.
 */
object OemGuide {

    data class Guide(val vendor: String, val steps: List<String>)

    fun guideFor(manufacturer: String, brand: String): Guide {
        val key = "$manufacturer $brand".lowercase()
        return when {
            "tecno" in key -> Guide(
                "Tecno",
                listOf(
                    "Open Phone Master → Toolbox → Auto-start management → allow Amuka.",
                    "Settings → Battery → App battery management → Amuka → No restrictions.",
                    "Recent apps → lock Amuka (padlock icon) so it survives memory cleanup.",
                ),
            )

            "infinix" in key -> Guide(
                "Infinix",
                listOf(
                    "Open Phone Master → Toolbox → Auto-start management → allow Amuka.",
                    "Settings → Battery → App battery management → Amuka → No restrictions.",
                    "Recent apps → lock Amuka so it survives memory cleanup.",
                ),
            )

            "itel" in key -> Guide(
                "itel",
                listOf(
                    "Open Phone Master → Auto-start management → allow Amuka.",
                    "Settings → Battery → App battery management → Amuka → No restrictions.",
                    "Recent apps → lock Amuka so it survives memory cleanup.",
                ),
            )

            "xiaomi" in key || "redmi" in key || "poco" in key -> Guide(
                "Xiaomi",
                listOf(
                    "Settings → Apps → Manage apps → Amuka → Autostart → on.",
                    "Same screen → Battery saver → No restrictions.",
                    "Security → Battery → App battery saver → Amuka → No restrictions.",
                ),
            )

            "samsung" in key -> Guide(
                "Samsung",
                listOf(
                    "Settings → Battery → Background usage limits → Never sleeping apps → add Amuka.",
                    "Settings → Apps → Amuka → Battery → Unrestricted.",
                ),
            )

            else -> Guide(
                "Android",
                listOf(
                    "Settings → Apps → Amuka → Battery → Unrestricted (if offered).",
                    "Disable any vendor \"battery saver\" that kills background apps for Amuka.",
                ),
            )
        }
    }
}
