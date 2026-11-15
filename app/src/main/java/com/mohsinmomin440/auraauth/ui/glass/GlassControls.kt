package com.mohsinmomin440.auraauth.ui.glass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohsinmomin440.auraauth.ui.theme.LocalGlassPalette

// ---------------------------------------------------------------------------
// Press-scale (spring scale-on-press used across every tappable glass surface).
// ---------------------------------------------------------------------------

/** Springy scale-on-press driven by an interaction source. */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource, pressedScale: Float = 0.96f): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

// ---------------------------------------------------------------------------
// GlassButton — pill button (normal / accent / destructive variants).
// ---------------------------------------------------------------------------

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: GlassButtonVariant = GlassButtonVariant.GLASS,
    enabled: Boolean = true,
) {
    val palette = LocalGlassPalette.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(percent = 50)
    val background: Brush = when (variant) {
        GlassButtonVariant.GLASS -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.08f))
        )
        GlassButtonVariant.ACCENT -> Brush.verticalGradient(
            listOf(palette.accent.copy(alpha = 0.90f), palette.accentDeep.copy(alpha = 0.90f))
        )
        GlassButtonVariant.DESTRUCTIVE -> Brush.verticalGradient(
            listOf(GlassColors.destructive.copy(alpha = 0.28f), GlassColors.destructive.copy(alpha = 0.20f))
        )
    }
    val borderColor = when (variant) {
        GlassButtonVariant.GLASS -> GlassColors.borderStrong
        GlassButtonVariant.ACCENT -> palette.accentSoft.copy(alpha = 0.45f)
        GlassButtonVariant.DESTRUCTIVE -> GlassColors.destructive.copy(alpha = 0.45f)
    }
    val contentColor = when (variant) {
        GlassButtonVariant.ACCENT -> Color.White
        else -> if (variant == GlassButtonVariant.DESTRUCTIVE) GlassColors.destructive else Color.White
    }
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(shape)
            .background(background)
            .glassBorderOutlined(borderColor)
            .pressScale(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

enum class GlassButtonVariant { GLASS, ACCENT, DESTRUCTIVE }

// ---------------------------------------------------------------------------
// GlassIconButton — round glass button with an icon.
// ---------------------------------------------------------------------------

@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 44,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.08f))))
            .pressScale(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(content = content)
    }
    // Tint is intentionally applied by the caller via LocalContentColor on the icon.
}

// ---------------------------------------------------------------------------
// GlassSwitch — iOS-style switch with a springy knob.
// ---------------------------------------------------------------------------

@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalGlassPalette.current
    val trackColor by animateColorAsStateCompat(
        if (checked) palette.accent else Color.White.copy(alpha = 0.20f)
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 380f),
        label = "switchKnob",
    )
    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(trackColor.copy(alpha = if (enabled) 1f else 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                enabled = enabled,
            ) { onCheckedChange(!checked) },
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobOffset, y = 2.dp)
                .size(27.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (enabled) 1f else 0.5f))
                .padding(0.dp),
        )
    }
}

@Composable
private fun animateColorAsStateCompat(target: Color): State<Color> {
    return androidx.compose.animation.animateColorAsState(
        targetValue = target,
        animationSpec = spring(stiffness = 380f),
        label = "switchTrack",
    )
}

// ---------------------------------------------------------------------------
// GlassSegmented — iOS segmented control with a sliding glass thumb.
// ---------------------------------------------------------------------------

@Composable
fun <T> GlassSegmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.08f)),
    ) {
        val itemWidth = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            targetValue = itemWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
            label = "segmentThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset + 3.dp, y = 3.dp)
                .size(width = itemWidth - 6.dp, height = 38.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(Color.White.copy(alpha = 0.22f)),
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                val isSelected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(option) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label(option),
                        color = if (isSelected) Color.White else GlassColors.secondaryText,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Section header (settings style: small caps, white 40%).
// ---------------------------------------------------------------------------

@Composable
fun GlassSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = GlassColors.tertiaryText,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        modifier = modifier.padding(start = 16.dp, bottom = 8.dp, top = 8.dp),
    )
}

// ---------------------------------------------------------------------------
// Toast state + host ("Code Copied" etc.) — glass pill, springy entrance.
// ---------------------------------------------------------------------------

class GlassToastState {
    var message by androidx.compose.runtime.mutableStateOf<String?>(null)
        private set

    fun show(text: String) {
        message = text
    }

    fun clear() {
        message = null
    }
}

@Composable
fun rememberGlassToastState(): GlassToastState = androidx.compose.runtime.remember { GlassToastState() }

@Composable
fun GlassToastHost(state: GlassToastState, modifier: Modifier = Modifier) {
    val visible = state.message != null
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn(
            animationSpec = spring(stiffness = 380f)
        ) + androidx.compose.animation.slideInVertically(
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 380f),
            initialOffsetY = { -it / 2 },
        ),
        exit = androidx.compose.animation.fadeOut(animationSpec = spring(stiffness = 500f)),
        modifier = modifier,
    ) {
        val text = state.message.orEmpty()
        androidx.compose.runtime.LaunchedEffect(text) {
            kotlinx.coroutines.delay(1500)
            state.clear()
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(Brush.verticalGradient(listOf(Color(0xFF2A2C36), Color(0xFF1A1C24))))
                .glassBorderOutlined(Color.White.copy(alpha = 0.22f))
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color(0xFF30D158),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(text = text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
