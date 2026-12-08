package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AtmosphericGlassBackground
import com.example.ui.components.GlassBox
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.ElectricIndigoLight
import com.example.ui.theme.GlassBorderDefault
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.ObsidianGlassCardElevated
import com.example.ui.theme.ObsidianGlassChip
import com.example.ui.theme.RestrainedRed
import com.example.ui.theme.SoftWhite

@Composable
fun PinLockScreen(
    isBiometricEnabled: Boolean = false,
    onUnlockAttempt: (String) -> Boolean,
    onBiometricUnlockRequest: (() -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (isBiometricEnabled && onBiometricUnlockRequest != null) {
            onBiometricUnlockRequest()
        }
    }

    fun addDigit(d: String) {
        if (pin.length < 4) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val newPin = pin + d
            pin = newPin
            error = false
            if (newPin.length == 4) {
                val success = onUnlockAttempt(newPin)
                if (!success) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    error = true
                    pin = ""
                }
            }
        }
    }

    fun removeDigit() {
        if (pin.isNotEmpty()) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            pin = pin.dropLast(1)
            error = false
        }
    }

    AtmosphericGlassBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp)
                .testTag("pin_lock_screen"),
            contentAlignment = Alignment.Center
        ) {
            GlassBox(
                modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                borderBrush = Brush.verticalGradient(listOf(GlassBorderTop, ElectricIndigo.copy(alpha = 0.45f)))
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 32.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(ElectricIndigo.copy(alpha = 0.16f))
                            .border(1.dp, ElectricIndigo.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Locked",
                            tint = ElectricIndigoLight,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("ECHO", color = SoftWhite, fontFamily = DisplayFontFamily, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("MONEY", color = ElectricIndigoLight, fontFamily = DisplayFontFamily, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Track. Monitor. Manage.", color = ElectricIndigoLight.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Enter your 4-digit PIN to unlock", color = MutedSilver, style = MaterialTheme.typography.bodySmall)

                    Spacer(modifier = Modifier.height(26.dp))

                    // Animated PIN Dots
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        for (i in 0 until 4) {
                            val filled = i < pin.length
                            val dotScale by animateFloatAsState(
                                targetValue = if (filled) 1.22f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "pin_dot_$i"
                            )
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .scale(dotScale)
                                    .clip(CircleShape)
                                    .background(if (filled) ElectricIndigoLight else ObsidianGlassChip)
                                    .border(
                                        1.5.dp,
                                        when {
                                            error -> RestrainedRed
                                            filled -> ElectricIndigo
                                            else -> GlassBorderDefault
                                        },
                                        CircleShape
                                    )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (error) "Wrong PIN. Please try again." else " ",
                        color = RestrainedRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Obsidian Keypad Grid
                    val keys = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf(if (isBiometricEnabled && onBiometricUnlockRequest != null) "BIO" else "", "0", "DEL")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        keys.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(0.86f),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                row.forEach { key ->
                                    when (key) {
                                        "BIO" -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(66.dp)
                                                    .clip(CircleShape)
                                                    .background(ElectricIndigo.copy(alpha = 0.2f))
                                                    .border(1.dp, ElectricIndigo.copy(alpha = 0.5f), CircleShape)
                                                    .clickable { onBiometricUnlockRequest?.invoke() }
                                                    .testTag("pin_biometric_button"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.Fingerprint,
                                                    contentDescription = "Biometric Unlock",
                                                    tint = ElectricIndigoLight,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }
                                        "" -> {
                                            Box(modifier = Modifier.size(66.dp))
                                        }
                                        "DEL" -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(66.dp)
                                                    .clip(CircleShape)
                                                    .background(ObsidianGlassChip)
                                                    .border(1.dp, GlassBorderDefault, CircleShape)
                                                    .clickable { removeDigit() }
                                                    .testTag("pin_delete_button"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Backspace,
                                                    contentDescription = "Delete digit",
                                                    tint = MutedSilver,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        else -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(66.dp)
                                                    .clip(CircleShape)
                                                    .background(ObsidianGlassCardElevated)
                                                    .border(1.dp, GlassBorderDefault, CircleShape)
                                                    .clickable { addDigit(key) }
                                                    .testTag("pin_digit_$key"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = key,
                                                    color = SoftWhite,
                                                    fontFamily = MonoFontFamily,
                                                    fontSize = 22.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
