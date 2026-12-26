package com.mrunutv.player.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * The one focus style of the app: whatever the remote is on turns white with dark text and
 * grows a little. No skin or highlight color is white, so focus never blends into a selected
 * or colored item (the Material buttons barely changed when focused on a TV).
 */
internal val FocusFill = Color.White
internal val FocusText = Color(0xFF120A2A)

private enum class TvButtonStyle { FILLED, OUTLINED, TEXT }

/** Drop-in for Material's Button on the TV: filled with the highlight color until focused. */
@Composable
internal fun TvButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors? = null,
    @Suppress("UNUSED_PARAMETER") border: BorderStroke? = null,
    content: @Composable RowScope.() -> Unit
) = TvButtonBase(TvButtonStyle.FILLED, onClick, modifier, enabled, colors, content)

/** Drop-in for Material's OutlinedButton: a thin outline until focused. */
@Composable
internal fun TvOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) = TvButtonBase(TvButtonStyle.OUTLINED, onClick, modifier, enabled, null, content)

/** Drop-in for Material's TextButton: just the label until focused. */
@Composable
internal fun TvTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") border: BorderStroke? = null,
    content: @Composable RowScope.() -> Unit
) = TvButtonBase(TvButtonStyle.TEXT, onClick, modifier, enabled, null, content)

@Composable
private fun TvButtonBase(
    style: TvButtonStyle,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    colors: ButtonColors?,
    content: @Composable RowScope.() -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val look = LocalLook.current
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "tvButtonScale")
    val shape = RoundedCornerShape(50)
    val background = when {
        focused -> FocusFill
        style == TvButtonStyle.FILLED -> colors?.containerColor ?: look.accent
        else -> Color.Transparent
    }
    val contentColor = when (style) {
        TvButtonStyle.FILLED -> colors?.contentColor ?: look.onAccent
        else -> Color.White
    }
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(background)
            .then(
                when {
                    focused -> Modifier.border(BorderStroke(3.dp, look.accent), shape)
                    style == TvButtonStyle.OUTLINED -> Modifier.border(BorderStroke(1.5.dp, Color(0x99FFFFFF)), shape)
                    else -> Modifier
                }
            )
            .onFocusChanged { focused = it.isFocused }
            // clickable takes focus itself. A separate focusable() around it would hold the focus
            // instead, and inside the player OK would then go to the player, not the button.
            .clickable(enabled = enabled, onClick = onClick)
            .defaultMinSize(minWidth = 64.dp, minHeight = 44.dp)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                // When focused, repaint the label and icons dark, whatever color they were given,
                // so they read on the white fill.
                Row(
                    Modifier
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            if (focused) drawRect(FocusText, blendMode = BlendMode.SrcAtop)
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
}
