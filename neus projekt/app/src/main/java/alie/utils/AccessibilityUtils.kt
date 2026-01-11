package alie.utils

import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate

object AccessibilityUtils {

    /**
     * Check if the user has enabled high contrast text in system settings
     */
    fun isHighContrastEnabled(context: Context): Boolean {
        return try {
            Settings.Secure.getInt(
                context.contentResolver,
                "high_text_contrast_enabled",
                0
            ) == 1
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Check if the user has enabled large text in system settings
     */
    fun isLargeTextEnabled(context: Context): Boolean {
        return try {
            val fontScale = Settings.System.getFloat(
                context.contentResolver,
                Settings.System.FONT_SCALE,
                1.0f
            )
            fontScale > 1.0f
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Check if TalkBack (screen reader) is enabled
     */
    fun isTalkBackEnabled(context: Context): Boolean {
        return try {
            Settings.Secure.getInt(
                context.contentResolver,
                "accessibility_enabled",
                0
            ) == 1
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Get the current font scale from system settings
     */
    fun getFontScale(context: Context): Float {
        return try {
            Settings.System.getFloat(
                context.contentResolver,
                Settings.System.FONT_SCALE,
                1.0f
            )
        } catch (e: Exception) {
            1.0f
        }
    }

    /**
     * Check if the device is in RTL layout direction
     */
    fun isRtlLayout(context: Context): Boolean {
        return context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
    }
}
