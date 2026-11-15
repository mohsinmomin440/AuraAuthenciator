package com.mohsinmomin440.auraauth.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohsinmomin440.auraauth.security.BiometricUnlock
import com.mohsinmomin440.auraauth.security.PinManager
import com.mohsinmomin440.auraauth.ui.glass.GlassButton
import com.mohsinmomin440.auraauth.ui.glass.GlassColors
import com.mohsinmomin440.auraauth.ui.glass.GlassPinPad
import com.mohsinmomin440.auraauth.ui.theme.LocalGlassPalette
import kotlinx.coroutines.delay
import java.util.Locale

/** The PIN gate flows. */
enum class PinFlow { CREATE, VERIFY, CHANGE }

private enum class PinStage { ENTER, CONFIRM, VERIFY, CHANGE_CURRENT }

/**
 * The PIN gate.
 *  - CREATE : enter 6 digits -> confirm -> PinManager.setPin.
 *  - VERIFY : unlock (strike counter + lockout countdown + optional biometric).
 *  - CHANGE : current PIN -> new PIN -> confirm -> PinManager.setPin.
 *
 * SECURITY:
 *  - The typed PIN lives in a CharArray wiped after every submission attempt.
 *  - While locked, the vault list is NOT composed behind this screen (AuraRoot switches
 *    trees), so no decrypted content can ever appear behind the gate — nothing to leak.
 *  - Wrong attempts show "N attempts left"; 5 wrong -> 30 s lockout; 10 wrong ->
 *    5 min lockout + RAM wipe (handled by PinManager/AuraViewModel).
 */
@Composable
fun PinLockScreen(
    flow: PinFlow,
    onFinished: () -> Unit,
    biometricAvailable: Boolean = false,
    onBiometricSuccess: () -> Unit = {},
    onCancel: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val palette = LocalGlassPalette.current

    var stage by remember {
        mutableStateOf(if (flow == PinFlow.VERIFY) PinStage.VERIFY else PinStage.ENTER)
    }
    var entered by remember { mutableStateOf(CharArray(PinManager.PIN_LENGTH)) }
    var enteredCount by remember { mutableStateOf(0) }
    var firstPin by remember { mutableStateOf(CharArray(PinManager.PIN_LENGTH)) }
    var firstPinCount by remember { mutableStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockedOut by remember { mutableStateOf(PinManager.isLockedOut(context)) }
    var lockoutRemaining by remember { mutableStateOf(0L) }
    var shakeKey by remember { mutableStateOf(0) }
    var biometricPrompted by remember { mutableStateOf(false) }

    val shake = remember { Animatable(0f) }

    fun submit() {
        val candidate = entered.copyOf(enteredCount)
        entered.fill('0')
        enteredCount = 0
        when (flow) {
            PinFlow.CREATE -> when (stage) {
                PinStage.ENTER -> {
                    candidate.copyInto(firstPin)
                    firstPinCount = candidate.size
                    stage = PinStage.CONFIRM
                    errorMessage = "Confirm your PIN"
                }
                PinStage.CONFIRM -> {
                    val matches = candidate.size == firstPinCount &&
                        candidate.contentEquals(firstPin.copyOf(firstPinCount))
                    if (matches) {
                        PinManager.setPin(context, candidate)
                        firstPin.fill('0')
                        firstPinCount = 0
                        candidate.fill('0')
                        onFinished()
                    } else {
                        firstPin.fill('0')
                        firstPinCount = 0
                        stage = PinStage.ENTER
                        errorMessage = "PINs didn't match. Start over."
                        candidate.fill('0')
                        shakeKey++
                    }
                }
                else -> Unit
            }
            PinFlow.VERIFY -> {
                if (PinManager.isLockedOut(context)) {
                    lockedOut = true
                    candidate.fill('0')
                    shakeKey++
                    return
                }
                val ok = PinManager.verifyPin(context, candidate)
                candidate.fill('0')
                if (ok) {
                    errorMessage = null
                    onFinished()
                } else {
                    lockedOut = PinManager.isLockedOut(context)
                    if (lockedOut) {
                        errorMessage = null
                    } else {
                        val attemptsLeft = PinManager.attemptsRemainingBeforeLongLockout(context)
                        errorMessage = "Incorrect PIN. $attemptsLeft attempts left."
                    }
                    shakeKey++
                }
            }
            PinFlow.CHANGE -> when (stage) {
                PinStage.CHANGE_CURRENT -> {
                    val ok = PinManager.verifyPin(context, candidate)
                    candidate.fill('0')
                    if (ok) {
                        stage = PinStage.ENTER
                        errorMessage = "Enter a new 6-digit PIN"
                    } else {
                        errorMessage = "Current PIN is incorrect"
                        shakeKey++
                    }
                }
                PinStage.ENTER -> {
                    candidate.copyInto(firstPin)
                    firstPinCount = candidate.size
                    stage = PinStage.CONFIRM
                    errorMessage = "Confirm your new PIN"
                }
                PinStage.CONFIRM -> {
                    val matches = candidate.size == firstPinCount &&
                        candidate.contentEquals(firstPin.copyOf(firstPinCount))
                    if (matches) {
                        PinManager.setPin(context, candidate)
                        firstPin.fill('0')
                        firstPinCount = 0
                        candidate.fill('0')
                        onCancel?.invoke() ?: onFinished()
                    } else {
                        firstPin.fill('0')
                        firstPinCount = 0
                        stage = PinStage.ENTER
                        errorMessage = "PINs didn't match. Start over."
                        candidate.fill('0')
                        shakeKey++
                    }
                }
                else -> Unit
            }
        }
    }

    // Lockout countdown ticker.
    LaunchedEffect(lockedOut) {
        while (lockedOut) {
            lockoutRemaining = PinManager.lockoutRemainingMillis(context)
            if (lockoutRemaining <= 0L) {
                lockedOut = false
                errorMessage = "You can try again now."
            }
            delay(250L)
        }
    }

    // Shake animation on wrong entry.
    LaunchedEffect(shakeKey) {
        if (shakeKey > 0) {
            shake.snapTo(0f)
            shake.animateTo(24f, spring(stiffness = 2400f, dampingRatio = 0.15f))
            shake.animateTo(-20f, spring(stiffness = 2400f, dampingRatio = 0.15f))
            shake.animateTo(14f, spring(stiffness = 2200f, dampingRatio = 0.2f))
            shake.animateTo(-8f, spring(stiffness = 2000f, dampingRatio = 0.3f))
            shake.animateTo(0f, spring(stiffness = 1600f, dampingRatio = 0.6f))
        }
    }

    // Auto-prompt biometrics once when available (VERIFY flow only).
    LaunchedEffect(biometricAvailable, lockedOut) {
        if (flow == PinFlow.VERIFY && biometricAvailable && !lockedOut && !biometricPrompted) {
            biometricPrompted = true
            delay(400)
            val activity = context as? androidx.fragment.app.FragmentActivity
            if (activity != null) {
                BiometricUnlock.authenticate(
                    activity = activity,
                    onSuccess = onBiometricSuccess,
                    onFailure = { /* stay on the PIN pad */ },
                )
            }
        }
    }

    val title = when {
        flow == PinFlow.VERIFY -> "Enter PIN"
        flow == PinFlow.CHANGE && stage == PinStage.CHANGE_CURRENT -> "Enter Current PIN"
        flow == PinFlow.CHANGE && stage == PinStage.CONFIRM -> "Confirm New PIN"
        flow == PinFlow.CREATE && stage == PinStage.CONFIRM -> "Confirm your PIN"
        else -> "Create a 6-digit PIN"
    }
    val subtitle = when {
        lockedOut -> "Try again in ${formatCountdown(lockoutRemaining)}"
        errorMessage != null -> errorMessage
        flow == PinFlow.CREATE -> "This PIN protects your codes on this device."
        else -> "Required every time you open AuraAuth."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05060B).copy(alpha = 0.55f))
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(palette.accentSoft.copy(alpha = 0.35f), palette.accent.copy(alpha = 0.15f))
                        ),
                        CircleShape,
                    )
                    .then(
                        Modifier.background(
                            androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f),
                            CircleShape,
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Security Gate",
                    tint = palette.accentSoft,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Aura Authenticator",
                color = Color.White,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = subtitle ?: "",
                color = if (lockedOut) palette.accentSoft else GlassColors.secondaryText,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(26.dp))

            // PIN dots.
            Row(
                modifier = Modifier.graphicsLayer { translationX = shake.value },
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                repeat(PinManager.PIN_LENGTH) { index ->
                    val filled = index < enteredCount
                    val scale by animateFloatAsState(
                        targetValue = if (filled) 1f else 0.82f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "pinDot",
                    )
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                alpha = if (filled) 1f else 0.35f
                            }
                            .background(
                                if (filled) Color.White else GlassColors.secondaryText,
                                CircleShape,
                            ),
                    )
                }
            }

            Spacer(Modifier.height(30.dp))

            GlassPinPad(
                onDigit = { digit ->
                    if (!lockedOut && enteredCount < PinManager.PIN_LENGTH) {
                        entered[enteredCount] = digit
                        enteredCount++
                        if (enteredCount == PinManager.PIN_LENGTH) {
                            submit()
                        }
                    }
                },
                onDelete = {
                    if (enteredCount > 0) {
                        entered[enteredCount - 1] = '0'
                        enteredCount--
                    }
                },
                onBiometric = if (flow == PinFlow.VERIFY && biometricAvailable && !lockedOut) {
                    {
                        val activity = context as? androidx.fragment.app.FragmentActivity
                        if (activity != null) {
                            BiometricUnlock.authenticate(
                                activity = activity,
                                onSuccess = onBiometricSuccess,
                                onFailure = {},
                            )
                        }
                    }
                } else {
                    null
                },
            )

            if (flow != PinFlow.VERIFY) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = "Opra has no recovery — remember your PIN.",
                    color = GlassColors.tertiaryText,
                    fontSize = 12.sp,
                )
            }

            if (onCancel != null) {
                Spacer(Modifier.height(16.dp))
                GlassButton(
                    text = "Cancel",
                    onClick = {
                        entered.fill('0')
                        firstPin.fill('0')
                        onCancel()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun formatCountdown(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
