package org.banana.project.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.banana.project.R
import org.banana.project.ui.theme.retroOutline
import org.banana.project.ui.theme.retroShadow

@Composable
fun MicrophoneAndStatus(
    isRecording: Boolean,
    hasPermission: Boolean,
    recognizedText: String,
    errorMessage: String?,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    canUndo: Boolean = false,
    onUndoClick: () -> Unit = {},
    onManualAddClick: () -> Unit = {},
    compactMode: Boolean = false,
    fillHeight: Boolean = false
) {
    Column(
        modifier = if (fillHeight) Modifier.fillMaxWidth().fillMaxHeight() else Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (fillHeight) Arrangement.SpaceBetween else Arrangement.Top
    ) {
        // Voice status pill
        val pillBg = if (isRecording) Color(0xFFDC2626) else Color.Black.copy(alpha = 0.28f)
        val dotColor = if (isRecording) Color.White else Color(0xFF34D399)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(pillBg)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = if (isRecording) "ESCUCHANDO VOZ..." else "LISTO PARA ESCUCHAR",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(modifier = Modifier.height(if (compactMode) 10.dp else 14.dp))

        MicrophoneButton(
            isRecording = isRecording,
            compactMode = compactMode,
            onPressStart = onPressStart,
            onPressEnd = onPressEnd
        )

        Spacer(modifier = Modifier.height(if (compactMode) 10.dp else 14.dp))

        // Transcript bubble
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.22f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "ÚLTIMA FRASE RECONOCIDA",
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "\"$recognizedText\"",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = if (compactMode) 16.sp else 18.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.tertiary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(if (compactMode) 10.dp else 14.dp))

        // Quick recovery & noisy-environment manual catalog actions
        val shadowColor = MaterialTheme.colorScheme.retroShadow
        val outlineColor = MaterialTheme.colorScheme.retroOutline
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onUndoClick,
                enabled = canUndo,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.5.dp,
                    MaterialTheme.colorScheme.onBackground.copy(alpha = if (canUndo) 0.45f else 0.18f)
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.2f),
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    disabledContainerColor = Color.Black.copy(alpha = 0.1f),
                    disabledContentColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f)
                ),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Deshacer",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Deshacer",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 3.dp, end = 3.dp)
                    .drawBehind {
                        drawRoundRect(
                            color = shadowColor,
                            topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                            size = this.size,
                            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                        )
                    }
            ) {
                Button(
                    onClick = onManualAddClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(2.dp, outlineColor),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Agregar manual",
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Manual",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun MicrophoneButton(
    isRecording: Boolean,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    compactMode: Boolean = false
) {
    val configuration = LocalConfiguration.current
    val rawSize = configuration.screenHeightDp * (if (compactMode) 0.17f else 0.22f)
    val baseSize = rawSize.coerceIn(104f, 152f).dp
    val ripple1Size = baseSize * 1.32f
    val ripple2Size = baseSize * 1.16f
    val outlineColor = MaterialTheme.colorScheme.retroOutline

    val infiniteTransition = rememberInfiniteTransition(label = "mic_animation")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isRecording) 1.14f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_scale"
    )

    val idleAlpha by infiniteTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_alpha"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(ripple1Size)
    ) {
        if (isRecording) {
            Box(
                modifier = Modifier
                    .size(ripple1Size)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(Color.Red.copy(alpha = 0.28f))
            )
            Box(
                modifier = Modifier
                    .size(ripple2Size)
                    .scale(scale * 1.06f)
                    .clip(CircleShape)
                    .background(Color.Red.copy(alpha = 0.45f))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(ripple2Size)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = idleAlpha))
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(baseSize)
                .clip(CircleShape)
                .background(if (isRecording) Color(0xFFEF4444) else MaterialTheme.colorScheme.surface)
                .border(3.dp, outlineColor, CircleShape)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            onPressStart()
                            tryAwaitRelease()
                            onPressEnd()
                        }
                    )
                }
        ) {
            Image(
                painter = painterResource(id = R.drawable.retro_microphone),
                contentDescription = "Microphone",
                modifier = Modifier.size(baseSize * 0.58f)
            )
        }
    }
}
