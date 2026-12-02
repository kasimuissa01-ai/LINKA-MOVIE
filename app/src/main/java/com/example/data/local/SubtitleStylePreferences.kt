package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

enum class SubtitleColorPreset(
    val key: String,
    val label: String,
    val androidColor: Int,
    val composeColor: Color
) {
    BLACK(
        key = "black",
        label = "Black",
        androidColor = android.graphics.Color.BLACK,
        composeColor = Color(0xFF000000)
    ),
    WHITE(
        key = "white",
        label = "White",
        androidColor = android.graphics.Color.WHITE,
        composeColor = Color(0xFFFFFFFF)
    ),
    AMBER(
        key = "amber",
        label = "Amber",
        androidColor = android.graphics.Color.rgb(255, 179, 0),
        composeColor = Color(0xFFFFB300)
    ),
    GREEN(
        key = "green",
        label = "Green",
        androidColor = android.graphics.Color.rgb(29, 185, 84),
        composeColor = Color(0xFF1DB954)
    );

    companion object {
        fun fromKey(raw: String?): SubtitleColorPreset {
            return entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: WHITE
        }
    }
}

data class SubtitleStyleConfig(
    val colorPreset: SubtitleColorPreset = SubtitleColorPreset.WHITE,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val bottomPaddingFraction: Float = DEFAULT_BOTTOM_PADDING_FRACTION,
    val shadowEnabled: Boolean = true,
    val backgroundEnabled: Boolean = false
) {
    fun fontSizeStepIndex(): Int {
        return FONT_SIZE_STEPS.indices.minByOrNull { idx ->
            abs(FONT_SIZE_STEPS[idx] - fontSizeSp)
        } ?: DEFAULT_FONT_SIZE_STEP_INDEX
    }

    fun normalizedPositionFraction(): Float {
        val span = (MAX_BOTTOM_PADDING_FRACTION - MIN_BOTTOM_PADDING_FRACTION).coerceAtLeast(0.01f)
        return ((bottomPaddingFraction - MIN_BOTTOM_PADDING_FRACTION) / span).coerceIn(0f, 1f)
    }

    companion object {
        val FONT_SIZE_STEPS = listOf(11f, 13f, 15f, 17f, 19f, 22f, 25f)
        const val DEFAULT_FONT_SIZE_STEP_INDEX = 2
        const val DEFAULT_FONT_SIZE_SP = 15f
        const val MIN_FONT_SIZE_SP = 11f
        const val MAX_FONT_SIZE_SP = 25f

        const val MIN_BOTTOM_PADDING_FRACTION = 0.04f
        const val MAX_BOTTOM_PADDING_FRACTION = 0.42f
        const val DEFAULT_BOTTOM_PADDING_FRACTION = 0.14f

        val DEFAULT = SubtitleStyleConfig()

        fun fontSizeForStep(stepIndex: Int): Float {
            return FONT_SIZE_STEPS[stepIndex.coerceIn(0, FONT_SIZE_STEPS.lastIndex)]
        }

        fun bottomPaddingFromNormalized(fraction: Float): Float {
            val clamped = fraction.coerceIn(0f, 1f)
            return MIN_BOTTOM_PADDING_FRACTION +
                clamped * (MAX_BOTTOM_PADDING_FRACTION - MIN_BOTTOM_PADDING_FRACTION)
        }
    }
}

/**
 * Global device-local store persisting subtitle styling across all movies and episodes.
 */
class SubtitleStyleStore private constructor(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _styleFlow = MutableStateFlow(readFromPrefs())
    val styleFlow: StateFlow<SubtitleStyleConfig> = _styleFlow.asStateFlow()

    fun currentStyle(): SubtitleStyleConfig = _styleFlow.value

    fun setStyle(config: SubtitleStyleConfig) {
        val sanitized = config.copy(
            fontSizeSp = config.fontSizeSp.coerceIn(
                SubtitleStyleConfig.MIN_FONT_SIZE_SP,
                SubtitleStyleConfig.MAX_FONT_SIZE_SP
            ),
            bottomPaddingFraction = config.bottomPaddingFraction.coerceIn(
                SubtitleStyleConfig.MIN_BOTTOM_PADDING_FRACTION,
                SubtitleStyleConfig.MAX_BOTTOM_PADDING_FRACTION
            )
        )
        _styleFlow.value = sanitized
        prefs.edit()
            .putString(KEY_COLOR_PRESET, sanitized.colorPreset.key)
            .putFloat(KEY_FONT_SIZE_SP, sanitized.fontSizeSp)
            .putFloat(KEY_BOTTOM_PADDING, sanitized.bottomPaddingFraction)
            .putBoolean(KEY_SHADOW_ENABLED, sanitized.shadowEnabled)
            .putBoolean(KEY_BACKGROUND_ENABLED, sanitized.backgroundEnabled)
            .apply()
    }

    fun updateStyle(transform: (SubtitleStyleConfig) -> SubtitleStyleConfig) {
        setStyle(transform(_styleFlow.value))
    }

    fun resetToDefault() {
        setStyle(SubtitleStyleConfig.DEFAULT)
    }

    private fun readFromPrefs(): SubtitleStyleConfig {
        val preset = SubtitleColorPreset.fromKey(prefs.getString(KEY_COLOR_PRESET, SubtitleColorPreset.WHITE.key))
        val sizeSp = prefs.getFloat(KEY_FONT_SIZE_SP, SubtitleStyleConfig.DEFAULT_FONT_SIZE_SP)
            .coerceIn(SubtitleStyleConfig.MIN_FONT_SIZE_SP, SubtitleStyleConfig.MAX_FONT_SIZE_SP)
        val bottomPad = prefs.getFloat(KEY_BOTTOM_PADDING, SubtitleStyleConfig.DEFAULT_BOTTOM_PADDING_FRACTION)
            .coerceIn(SubtitleStyleConfig.MIN_BOTTOM_PADDING_FRACTION, SubtitleStyleConfig.MAX_BOTTOM_PADDING_FRACTION)
        val shadow = prefs.getBoolean(KEY_SHADOW_ENABLED, true)
        val background = prefs.getBoolean(KEY_BACKGROUND_ENABLED, false)
        return SubtitleStyleConfig(
            colorPreset = preset,
            fontSizeSp = sizeSp,
            bottomPaddingFraction = bottomPad,
            shadowEnabled = shadow,
            backgroundEnabled = background
        )
    }

    companion object {
        private const val PREFS_NAME = "movieroom_subtitle_style_prefs"
        private const val KEY_COLOR_PRESET = "subtitle_color_preset"
        private const val KEY_FONT_SIZE_SP = "subtitle_font_size_sp"
        private const val KEY_BOTTOM_PADDING = "subtitle_bottom_padding_fraction"
        private const val KEY_SHADOW_ENABLED = "subtitle_shadow_enabled"
        private const val KEY_BACKGROUND_ENABLED = "subtitle_background_enabled"

        @Volatile
        private var instance: SubtitleStyleStore? = null

        fun getInstance(context: Context): SubtitleStyleStore {
            return instance ?: synchronized(this) {
                instance ?: SubtitleStyleStore(context).also { instance = it }
            }
        }
    }
}
