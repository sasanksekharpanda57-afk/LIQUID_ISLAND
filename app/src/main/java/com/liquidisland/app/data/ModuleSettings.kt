package com.liquidisland.app.data

/**
 * Configurable double-tap gesture actions on the collapsed Dynamic Island pill.
 */
enum class DoubleTapAction(val label: String) {
    TOGGLE_EXPAND("Expand / Collapse"),
    OPEN_UPI("Launch UPI / QR"),
    TOGGLE_FLASHLIGHT("Toggle Flashlight"),
    OPEN_SHELF("Open Drop Shelf"),
    OPEN_REMINDER("Quick Reminder"),
    NONE("Disabled");

    companion object {
        fun fromName(raw: String?): DoubleTapAction =
            entries.firstOrNull { it.name == raw } ?: TOGGLE_EXPAND
    }
}

/**
 * Configurable edge-swipe scrub behavior along the collapsed pill.
 */
enum class EdgeSwipeMode(val label: String) {
    BRIGHTNESS("Brightness"),
    VOLUME("Volume"),
    NONE("Off");

    companion object {
        fun fromName(raw: String?, fallback: EdgeSwipeMode): EdgeSwipeMode =
            entries.firstOrNull { it.name == raw } ?: fallback
    }
}

/**
 * Source mode for the horizontal-swipe App Dock.
 */
enum class AppDockSource(val label: String) {
    PINNED("Pinned Apps"),
    RECENT("Recent Apps");

    companion object {
        fun fromName(raw: String?): AppDockSource =
            entries.firstOrNull { it.name == raw } ?: PINNED
    }
}

/**
 * Visual rendering style for the Dynamic Island pill overlay.
 */
enum class VisualMode(val label: String, val subtitle: String) {
    LIQUID_GLASS(
        "Liquid Glass (Full)",
        "API 33+ AGSL shader, blur behind, gyro specular & touch ripple"
    ),
    FROSTED_LITE(
        "Frosted Glass (Lite)",
        "Translucent gradient glass with static specular rim (low power)"
    ),
    SOLID_AMOLED(
        "Solid AMOLED Black",
        "Pure #000000 black pill (zero shader & blur overhead)"
    );

    companion object {
        fun fromName(raw: String?): VisualMode =
            entries.firstOrNull { it.name == raw } ?: LIQUID_GLASS
    }
}

/**
 * Modular feature toggles and user preferences persisted in Preferences DataStore.
 * Every Phase 2 feature can be independently toggled ON/OFF without affecting Phase 1.
 */
data class ModuleSettings(
    // Visual rendering mode
    val visualMode: VisualMode = VisualMode.LIQUID_GLASS,

    // Module 1: Shelf & Clipboard
    val screenshotShelfEnabled: Boolean = true,
    val clipboardCatcherEnabled: Boolean = true,

    // Module 2: Essential Space Bridge
    val essentialBridgeEnabled: Boolean = true,

    // Module 3: Swipe App Dock & Quick Actions
    val appDockEnabled: Boolean = true,
    val appDockSource: AppDockSource = AppDockSource.PINNED,
    val pinnedPackages: List<String> = emptyList(),
    val edgeSwipeScrubEnabled: Boolean = true,
    val edgeSwipeLeftMode: EdgeSwipeMode = EdgeSwipeMode.BRIGHTNESS,
    val edgeSwipeRightMode: EdgeSwipeMode = EdgeSwipeMode.VOLUME,
    val doubleTapAction: DoubleTapAction = DoubleTapAction.TOGGLE_EXPAND,
    val upiLauncherEnabled: Boolean = true,
    val upiPackageName: String = "",
    val flashlightCardEnabled: Boolean = true,

    // Module 4: Live System Animations & Smart Utilities
    val bluetoothAnimEnabled: Boolean = true,
    val hotspotAnimEnabled: Boolean = true,
    val chargingAnimEnabled: Boolean = true,
    val otpCatcherEnabled: Boolean = true,
    val downloadProgressEnabled: Boolean = true,
    val timerEnabled: Boolean = true,
    val splitPillEnabled: Boolean = true,
    val politeModeEnabled: Boolean = true
)
