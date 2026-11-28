package com.ezfinance.app.ui.common

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion

/** Self-measuring shimmer; a solid base underneath guarantees a painted first frame. */
fun Modifier.shimmer(): Modifier = composed {
    val colors = LocalAppColors.current
    val reduceMotion = LocalReduceMotion.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val offsetX by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -2f * size.width,
        targetValue = 2f * size.width,
        // infiniteRepeatable rejects 0-duration specs; reduced motion is handled
        // by not applying the animated brush below, never by a zero-duration spec.
        animationSpec = infiniteRepeatable(
            animation = tween<Float>(durationMillis = 1000),
        ),
        label = "shimmer-offset",
    )
    if (reduceMotion) {
        background(colors.shimmerBase)
    } else {
        background(
            Brush.linearGradient(
                colors = listOf(colors.shimmerBase, colors.shimmerLine, colors.shimmerBase),
                start = Offset(offsetX, 0f),
                end = Offset(offsetX + size.width, size.height.toFloat()),
            ),
        ).onGloballyPositioned { size = it.size }
    }
}

@Composable
fun EZButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Pressable(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(MaterialTheme.shapes.small)
                .background(if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 16.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun EZCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .padding(16.dp),
        content = { Column { content() } },
    )
}

@Composable
@Suppress("DEPRECATION") // Material3's SecureTextField migration is tracked for a later slice.
fun EZField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    singleLine: Boolean = true,
    password: Boolean = false,
) {
    Column(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            isError = error != null,
            singleLine = singleLine,
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation()
            else androidx.compose.ui.text.input.VisualTransformation.None,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
fun EZErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(24.dp)) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        EZButton(text = "Retry", onClick = onRetry)
    }
}

@Composable
fun EZSkeleton(
    modifier: Modifier = Modifier,
    rows: Int = 4,
) {
    val colors = LocalAppColors.current
    Column(modifier.fillMaxWidth()) {
        repeat(rows) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(colors.shimmerBase)
                    .shimmer(),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}
