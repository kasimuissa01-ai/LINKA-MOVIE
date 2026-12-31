package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SubtitleColorPreset
import com.example.data.local.SubtitleStyleConfig
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Side-panel subtitle customizer overlay for the dedicated fullscreen video player:
 * - Left pane keeps the playing video visible with a live styled sample subtitle preview.
 * - Right translucent drawer smoothly slides in with Font Color, Font Size, Position,
 *   Shadow, Background, and Reset controls.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun SubtitleCustomizerOverlay(
    visible: Boolean,
    style: SubtitleStyleConfig,
    onColorSelected: (SubtitleColorPreset) -> Unit,
    onFontSizeSelected: (Float) -> Unit,
    onPositionSelected: (Float) -> Unit,
    onShadowChanged: (Boolean) -> Unit,
    onBackgroundChanged: (Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val drawerWidth = (maxWidth * 0.41f).coerceIn(276.dp, 380.dp)
            val tealAccent = Color(0xFF8A8A8A)
            val greenToggle = Color(0xFF8A8A8A)

            Row(modifier = Modifier.fillMaxSize()) {
                // Left Live Video & Preview Area (tapping outside closes the drawer cleanly)
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { onDismiss() }
                ) {
                    val bottomOffset = (maxHeight * style.bottomPaddingFraction).coerceAtLeast(10.dp)
                    val previewBgColor = if (style.backgroundEnabled) {
                        Color(0xAF000000)
                    } else {
                        Color.Transparent
                    }
                    val shadowSpec = if (style.shadowEnabled) {
                        val shadowColor = if (style.colorPreset == SubtitleColorPreset.BLACK) {
                            Color(0xFFFFFFFF).copy(alpha = 0.9f)
                        } else {
                            Color.Black.copy(alpha = 0.95f)
                        }
                        Shadow(
                            color = shadowColor,
                            offset = Offset(1.5f, 2f),
                            blurRadius = 4f
                        )
                    } else {
                        null
                    }

                    Box(
                        contentAlignment = Alignment.BottomCenter,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp)
                            .padding(bottom = bottomOffset)
                    ) {
                        Text(
                            text = "Preview of subtitle style.",
                            style = TextStyle(
                                color = style.colorPreset.composeColor,
                                fontSize = style.fontSizeSp.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                shadow = shadowSpec
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(previewBgColor)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("subtitle_preview_text")
                        )
                    }
                }

                // Right Translucent Style Drawer
                Surface(
                    color = Color(0xE01B1E24),
                    border = BorderStroke(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.08f)),
                    modifier = Modifier
                        .animateEnterExit(
                            enter = slideInHorizontally(tween(240)) { it },
                            exit = slideOutHorizontally(tween(200)) { it }
                        )
                        .width(drawerWidth)
                        .fillMaxHeight()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { /* Consume taps inside drawer */ }
                        .testTag("subtitle_customizer_drawer")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(
                                WindowInsets.navigationBars
                                    .union(WindowInsets.displayCutout)
                                    .only(WindowInsetsSides.End + WindowInsetsSides.Vertical)
                            )
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        // Header Row: "Font color" + top-right X close
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Font color",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("subtitle_customizer_close")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Subtitle Settings",
                                    tint = Color(0xFFFFFFFF).copy(alpha = 0.85f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Color Swatches Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SubtitleColorPreset.entries.forEach { preset ->
                                val isSelected = preset == style.colorPreset
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { onColorSelected(preset) }
                                        .testTag("subtitle_color_${preset.key}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .then(
                                                if (isSelected) {
                                                    Modifier.border(1.8.dp, Color(0xFFFFFFFF), CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .padding(3.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                                .background(preset.composeColor)
                                                .then(
                                                    if (preset == SubtitleColorPreset.BLACK && !isSelected) {
                                                        Modifier.border(
                                                            1.dp,
                                                            Color(0xFFFFFFFF).copy(alpha = 0.25f),
                                                            CircleShape
                                                        )
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Font Size Section
                        Text(
                            text = "Font size",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val sizeSteps = SubtitleStyleConfig.FONT_SIZE_STEPS
                        val currentStepIndex = style.fontSizeStepIndex()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = {
                                    val prevIdx = (currentStepIndex - 1).coerceAtLeast(0)
                                    onFontSizeSelected(SubtitleStyleConfig.fontSizeForStep(prevIdx))
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("subtitle_size_decrease")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ZoomOut,
                                    contentDescription = "Decrease subtitle size",
                                    tint = Color(0xFFFFFFFF).copy(alpha = 0.9f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Slider(
                                value = currentStepIndex.toFloat(),
                                onValueChange = { raw ->
                                    val idx = raw.roundToInt().coerceIn(0, sizeSteps.lastIndex)
                                    onFontSizeSelected(SubtitleStyleConfig.fontSizeForStep(idx))
                                },
                                valueRange = 0f..sizeSteps.lastIndex.toFloat(),
                                steps = (sizeSteps.size - 2).coerceAtLeast(0),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFFFFFFF),
                                    activeTrackColor = tealAccent,
                                    inactiveTrackColor = Color(0xFFFFFFFF).copy(alpha = 0.24f),
                                    activeTickColor = Color(0xFFFFFFFF).copy(alpha = 0.85f),
                                    inactiveTickColor = Color(0xFFFFFFFF).copy(alpha = 0.65f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("subtitle_size_slider")
                            )
                            IconButton(
                                onClick = {
                                    val nextIdx = (currentStepIndex + 1).coerceAtMost(sizeSteps.lastIndex)
                                    onFontSizeSelected(SubtitleStyleConfig.fontSizeForStep(nextIdx))
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("subtitle_size_increase")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ZoomIn,
                                    contentDescription = "Increase subtitle size",
                                    tint = Color(0xFFFFFFFF).copy(alpha = 0.9f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Vertical Position Section
                        Text(
                            text = "Position",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val normalizedPos = style.normalizedPositionFraction()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = {
                                    val nextNorm = (normalizedPos - 0.12f).coerceIn(0f, 1f)
                                    onPositionSelected(SubtitleStyleConfig.bottomPaddingFromNormalized(nextNorm))
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("subtitle_position_down")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerticalAlignBottom,
                                    contentDescription = "Move subtitles lower",
                                    tint = Color(0xFFFFFFFF).copy(alpha = 0.9f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Slider(
                                value = normalizedPos,
                                onValueChange = { norm ->
                                    onPositionSelected(SubtitleStyleConfig.bottomPaddingFromNormalized(norm))
                                },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFFFFFFF),
                                    activeTrackColor = tealAccent,
                                    inactiveTrackColor = Color(0xFFFFFFFF).copy(alpha = 0.24f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("subtitle_position_slider")
                            )
                            IconButton(
                                onClick = {
                                    val nextNorm = (normalizedPos + 0.12f).coerceIn(0f, 1f)
                                    onPositionSelected(SubtitleStyleConfig.bottomPaddingFromNormalized(nextNorm))
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("subtitle_position_up")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerticalAlignTop,
                                    contentDescription = "Move subtitles higher",
                                    tint = Color(0xFFFFFFFF).copy(alpha = 0.9f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Shadow Switch Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Shadow",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Switch(
                                checked = style.shadowEnabled,
                                onCheckedChange = onShadowChanged,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFFFFFFFF),
                                    checkedTrackColor = greenToggle,
                                    uncheckedThumbColor = Color(0xFFFFFFFF),
                                    uncheckedTrackColor = Color(0xFFFFFFFF).copy(alpha = 0.22f),
                                    uncheckedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier.testTag("subtitle_shadow_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Background Switch Row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Background",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Switch(
                                checked = style.backgroundEnabled,
                                onCheckedChange = onBackgroundChanged,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFFFFFFFF),
                                    checkedTrackColor = greenToggle,
                                    uncheckedThumbColor = Color(0xFFFFFFFF),
                                    uncheckedTrackColor = Color(0xFFFFFFFF).copy(alpha = 0.22f),
                                    uncheckedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier.testTag("subtitle_background_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Centered Reset Button
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = onReset,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFFFFFF).copy(alpha = 0.14f),
                                    contentColor = TextPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("subtitle_customizer_reset")
                            ) {
                                Text(
                                    text = "Reset",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
