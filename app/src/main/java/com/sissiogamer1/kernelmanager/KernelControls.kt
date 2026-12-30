@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.sissiogamer1.kernelmanager

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private enum class BypassVisualState {
    Loading,
    Off,
    Active,
}

@Composable
fun BypassChargingCard(
    info: KernelInfo?,
    busy: Boolean,
    error: String?,
    onToggle: (Boolean) -> Unit,
) {
    val isSuzumi = info?.isSuzumi == true
    val rootAvailable = info?.rootAvailable == true
    val supported = info?.bypassSupported == true
    val enabled = info?.bypassEnabled == true
    val active = info?.bypassActive == true
    val warning = info != null && (!isSuzumi || !rootAvailable || !supported)
    val visualState = when {
        info == null || busy || (enabled && !active) -> BypassVisualState.Loading
        enabled && active -> BypassVisualState.Active
        else -> BypassVisualState.Off
    }
    val containerColor = if (enabled) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (enabled) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val supportingColor = if (enabled) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val stateContainerColor = when {
        visualState == BypassVisualState.Active -> MaterialTheme.colorScheme.primary
        warning -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val stateContentColor = when {
        visualState == BypassVisualState.Active -> MaterialTheme.colorScheme.onPrimary
        warning -> MaterialTheme.colorScheme.onErrorContainer
        visualState == BypassVisualState.Loading -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = stateContainerColor,
                    contentColor = stateContentColor,
                ) {
                    Box(
                        modifier = Modifier.size(52.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = visualState,
                            transitionSpec = {
                                (fadeIn(tween(180)) + scaleIn(initialScale = 0.72f)) togetherWith
                                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.72f))
                            },
                            label = "bypassVisualState",
                        ) { state ->
                            when (state) {
                                BypassVisualState.Loading -> LoadingIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = stateContentColor,
                                )
                                BypassVisualState.Active -> Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Active",
                                    modifier = Modifier.size(28.dp),
                                )
                                BypassVisualState.Off -> Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Off",
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Charging bypass",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "Kernel-managed charging pause",
                        style = MaterialTheme.typography.bodyMedium,
                        color = supportingColor,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    enabled = supported && !busy,
                    thumbContent = if (enabled) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            if (supported && info?.bypassDiagnostics?.isNotBlank() == true) {
                Text(
                    text = info.bypassDiagnostics,
                    style = MaterialTheme.typography.labelSmall,
                    color = supportingColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Only bypass_charging is written. The kernel handles pause timing and MIVR.",
                style = MaterialTheme.typography.bodySmall,
                color = supportingColor,
            )
            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
