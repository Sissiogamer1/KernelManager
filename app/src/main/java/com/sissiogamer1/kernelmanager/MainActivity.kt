@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.sissiogamer1.kernelmanager

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KernelManagerApp()
        }
    }
}

private const val PREFS_NAME = "settings"
private const val KEY_DARK_THEME = "dark_theme"
private const val KEY_ABSOLUTE_BLACK = "absolute_black"
private const val KEY_MONET_COLORS = "monet_colors"

private fun loadDarkTheme(context: Context, systemDark: Boolean): Boolean {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    return if (prefs.contains(KEY_DARK_THEME)) {
        prefs.getBoolean(KEY_DARK_THEME, systemDark)
    } else {
        systemDark
    }
}

private fun saveDarkTheme(context: Context, darkTheme: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_DARK_THEME, darkTheme)
        .apply()
}

private fun loadAbsoluteBlack(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(KEY_ABSOLUTE_BLACK, false)
}

private fun saveAbsoluteBlack(context: Context, absoluteBlack: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_ABSOLUTE_BLACK, absoluteBlack)
        .apply()
}

private fun loadMonetColors(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(KEY_MONET_COLORS, false)
}

private fun saveMonetColors(context: Context, monetColors: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_MONET_COLORS, monetColors)
        .apply()
}

private fun syncBypassStore(info: KernelInfo) {
    if (!info.isSuzumi) return
    BypassStateStore.update(
        BypassStatus(
            isSuzumi = true,
            supported = info.bypassSupported,
            enabled = info.bypassEnabled,
            active = info.bypassActive,
        ),
    )
}

@Composable
private fun KernelManagerApp() {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    var darkTheme by rememberSaveable {
        mutableStateOf(loadDarkTheme(context, systemDark))
    }
    var absoluteBlack by rememberSaveable {
        mutableStateOf(loadAbsoluteBlack(context))
    }
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var monetColors by rememberSaveable {
        mutableStateOf(loadMonetColors(context) && supportsDynamicColor)
    }
    var kernelInfo by remember { mutableStateOf<KernelInfo?>(null) }
    var bypassBusy by remember { mutableStateOf(false) }
    var bypassError by remember { mutableStateOf<String?>(null) }
    var showUnsupportedDialog by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    var hasResumed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = context as? LifecycleOwner

    LaunchedEffect(Unit) {
        val basic = withContext(Dispatchers.IO) {
            loadBasicKernelInfo()
        }
        kernelInfo = basic
        if (!basic.isSuzumi) {
            showUnsupportedDialog = true
        } else {
            val loaded = withContext(Dispatchers.IO) {
                loadRootKernelInfo(context, basic)
            }
            kernelInfo = loaded
            syncBypassStore(loaded)
            BypassTileService.requestRefresh(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = if (lifecycleOwner == null) {
            null
        } else {
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        resumed = true
                        if (!hasResumed) {
                            hasResumed = true
                        } else if (!bypassBusy) {
                            scope.launch {
                                val base = kernelInfo ?: withContext(Dispatchers.IO) {
                                    loadBasicKernelInfo()
                                }
                                val updated = withContext(Dispatchers.IO) {
                                    loadRootKernelInfo(context, base)
                                }
                                kernelInfo = updated
                                syncBypassStore(updated)
                                bypassError = null
                                BypassTileService.requestRefresh(context)
                            }
                        }
                    }
                    Lifecycle.Event.ON_PAUSE -> resumed = false
                    else -> {}
                }
            }
        }
        if (lifecycleOwner != null && observer != null) {
            lifecycleOwner.lifecycle.addObserver(observer)
        }
        onDispose {
            if (lifecycleOwner != null && observer != null) {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    val toggleBypass: (Boolean) -> Unit = { checked ->
        if (!bypassBusy) {
            bypassBusy = true
            bypassError = null
            scope.launch {
                val base = kernelInfo ?: withContext(Dispatchers.IO) {
                    loadBasicKernelInfo()
                }
                val result = withContext(Dispatchers.IO) {
                    setBypassCharging(checked)
                }
                val status = result.getOrNull()
                if (status != null) {
                    val updated = base.copy(
                        bypassSupported = base.isSuzumi && base.rootAvailable && status.supported,
                        bypassEnabled = status.enabled,
                        bypassActive = status.active,
                        bypassDiagnostics = status.diagnostics.ifEmpty {
                            base.bypassDiagnostics
                        },
                    )
                    kernelInfo = updated
                    syncBypassStore(updated)
                } else {
                    bypassError = result.exceptionOrNull()?.message
                        ?: "Unable to update bypass charging"
                    val updated = withContext(Dispatchers.IO) {
                        loadBypassState(base)
                    }
                    if (updated != null) {
                        kernelInfo = updated
                        syncBypassStore(updated)
                    }
                }
                BypassTileService.requestRefresh(context)
                bypassBusy = false
            }
        }
    }

    LaunchedEffect(kernelInfo?.isSuzumi, kernelInfo?.rootAvailable, bypassBusy, resumed) {
        if (resumed && !bypassBusy && kernelInfo?.rootAvailable == true &&
            kernelInfo?.isSuzumi == true
        ) {
            while (true) {
                delay(1000)
                val base = kernelInfo ?: break
                val updated = withContext(Dispatchers.IO) {
                    loadBypassState(base)
                }
                if (updated != null && updated != kernelInfo) {
                    kernelInfo = updated
                    syncBypassStore(updated)
                }
            }
        }
    }

    KernelManagerTheme(
        darkTheme = darkTheme,
        absoluteBlack = absoluteBlack,
        monetColors = monetColors,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                val info = kernelInfo
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Kernel Manager",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        if (info != null) {
                            Text(
                                text = if (info.isSuzumi) "Suzumi GKI" else "Unsupported kernel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (info.isSuzumi) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                    }
                }

                if (info != null && info.isSuzumi) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 1.dp,
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                InfoItem(label = "Kernel", value = info.release)
                                InfoItem(label = "Build date", value = info.buildDate)
                                InfoItem(label = "Root manager", value = info.rootManager)
                                InfoItem(label = "SUSFS", value = info.susfsVersion)
                                InfoItem(label = "Device model", value = Build.MODEL)
                                InfoItem(
                                    label = "Android API",
                                    value = "${Build.VERSION.SDK_INT} (Android ${Build.VERSION.RELEASE})",
                                )
                                InfoItem(label = "Custom ROM", value = info.customRom)
                            }
                        }
                    }
                }

                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Dark theme",
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = "Use dark colors",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = darkTheme,
                                    onCheckedChange = { checked ->
                                        darkTheme = checked
                                        saveDarkTheme(context, checked)
                                        if (!checked && absoluteBlack) {
                                            absoluteBlack = false
                                            saveAbsoluteBlack(context, false)
                                        }
                                    },
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Absolute black",
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = "Pitch black background and darker surfaces",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = absoluteBlack,
                                    onCheckedChange = { checked ->
                                        absoluteBlack = checked
                                        saveAbsoluteBlack(context, checked)
                                        if (checked && !darkTheme) {
                                            darkTheme = true
                                            saveDarkTheme(context, true)
                                        }
                                    },
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "System Monet colors",
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = if (supportsDynamicColor) {
                                            "Use wallpaper accent colors"
                                        } else {
                                            "Requires Android 12 or newer"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = monetColors && supportsDynamicColor,
                                    onCheckedChange = { checked ->
                                        monetColors = checked
                                        saveMonetColors(context, checked)
                                    },
                                    enabled = supportsDynamicColor,
                                )
                            }
                        }
                    }
                }

                if (info?.isSuzumi != false) {
                    item {
                        BypassChargingCard(
                            info = kernelInfo,
                            busy = bypassBusy,
                            error = bypassError,
                            onToggle = toggleBypass,
                        )
                    }
                }

            }
        }
        if (showUnsupportedDialog) {
            UnsupportedKernelDialog(onDismiss = { showUnsupportedDialog = false })
        }
    }
}

@Composable
private fun UnsupportedKernelDialog(onDismiss: () -> Unit) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Box(
                        modifier = Modifier.size(52.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Text(
                    text = "Unsupported kernel",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "This kernel is not Suzumi GKI. Kernel-specific controls are unavailable.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(onClick = onDismiss) {
                        Text("OK")
                    }
                }
            }
        }
    }
}

@Composable
private fun KernelManagerTheme(
    darkTheme: Boolean,
    absoluteBlack: Boolean,
    monetColors: Boolean,
    content: @Composable () -> Unit,
) {
    val effectiveDark = darkTheme || absoluteBlack
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            WindowCompat.getInsetsController(activity.window, view).apply {
                isAppearanceLightStatusBars = !effectiveDark
                isAppearanceLightNavigationBars = !effectiveDark
            }
        }
    }

    MaterialExpressiveTheme(
        colorScheme = animatedColorScheme(darkTheme, absoluteBlack, monetColors),
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}

private enum class ThemeMode { Light, Dark, Black }

private fun schemeAtMode(
    light: ColorScheme,
    dark: ColorScheme,
    black: ColorScheme,
    value: Float,
): ColorScheme {
    return if (value <= 1f) {
        lerpColorScheme(light, dark, value.coerceIn(0f, 1f))
    } else {
        lerpColorScheme(dark, black, (value - 1f).coerceIn(0f, 1f))
    }
}

@Composable
private fun animatedColorScheme(
    darkTheme: Boolean,
    absoluteBlack: Boolean,
    monetColors: Boolean,
): ColorScheme {
    val context = LocalContext.current
    val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val fixedLight = remember { expressiveLightColorScheme() }
    val fixedDark = remember { darkColorScheme() }
    val fixedBlack = remember(fixedDark) { absoluteBlackScheme(fixedDark) }
    val dynamicLight = remember(dynamicAvailable) {
        if (dynamicAvailable) dynamicLightColorScheme(context) else fixedLight
    }
    val dynamicDark = remember(dynamicAvailable) {
        if (dynamicAvailable) dynamicDarkColorScheme(context) else fixedDark
    }
    val dynamicBlack = remember(dynamicDark) { absoluteBlackScheme(dynamicDark) }
    val mode = when {
        absoluteBlack -> ThemeMode.Black
        darkTheme -> ThemeMode.Dark
        else -> ThemeMode.Light
    }
    val modeTransition = updateTransition(targetState = mode, label = "themeModeTransition")
    val modeValue by modeTransition.animateFloat(
        transitionSpec = {
            tween(durationMillis = 220, easing = FastOutSlowInEasing)
        },
        label = "themeMode",
    ) { state ->
        when (state) {
            ThemeMode.Light -> 0f
            ThemeMode.Dark -> 1f
            ThemeMode.Black -> 2f
        }
    }
    val monetEnabled = monetColors && dynamicAvailable
    val monetTransition = updateTransition(
        targetState = monetEnabled,
        label = "monetTransition",
    )
    val monetValue by monetTransition.animateFloat(
        transitionSpec = {
            tween(durationMillis = 220, easing = FastOutSlowInEasing)
        },
        label = "monetValue",
    ) { enabled ->
        if (enabled) 1f else 0f
    }
    val fixedScheme = schemeAtMode(fixedLight, fixedDark, fixedBlack, modeValue)
    val dynamicScheme = schemeAtMode(dynamicLight, dynamicDark, dynamicBlack, modeValue)
    return when {
        monetValue <= 0f -> fixedScheme
        monetValue >= 1f -> dynamicScheme
        else -> lerpColorScheme(fixedScheme, dynamicScheme, monetValue)
    }
}

private fun absoluteBlackScheme(base: ColorScheme): ColorScheme = base.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = lerp(Color.Black, base.surfaceContainerLow, 0.86f),
    surfaceContainer = lerp(Color.Black, base.surfaceContainer, 0.87f),
    surfaceContainerHigh = lerp(Color.Black, base.surfaceContainerHigh, 0.88f),
    surfaceContainerHighest = lerp(Color.Black, base.surfaceContainerHighest, 0.90f),
    surfaceBright = lerp(Color.Black, base.surfaceBright, 0.92f),
    surfaceVariant = lerp(Color.Black, base.surfaceVariant, 0.86f),
    surfaceTint = base.primary,
    outlineVariant = lerp(Color.Black, base.outlineVariant, 0.87f),
    primaryContainer = lerp(Color.Black, base.primaryContainer, 0.82f),
    secondaryContainer = lerp(Color.Black, base.secondaryContainer, 0.82f),
    tertiaryContainer = lerp(Color.Black, base.tertiaryContainer, 0.82f),
    errorContainer = lerp(Color.Black, base.errorContainer, 0.82f),
    scrim = Color.Black,
)

private fun lerpColorScheme(light: ColorScheme, dark: ColorScheme, t: Float): ColorScheme {
    fun mix(a: Color, b: Color) = lerp(a, b, t)
    return light.copy(
        primary = mix(light.primary, dark.primary),
        onPrimary = mix(light.onPrimary, dark.onPrimary),
        primaryContainer = mix(light.primaryContainer, dark.primaryContainer),
        onPrimaryContainer = mix(light.onPrimaryContainer, dark.onPrimaryContainer),
        inversePrimary = mix(light.inversePrimary, dark.inversePrimary),
        secondary = mix(light.secondary, dark.secondary),
        onSecondary = mix(light.onSecondary, dark.onSecondary),
        secondaryContainer = mix(light.secondaryContainer, dark.secondaryContainer),
        onSecondaryContainer = mix(light.onSecondaryContainer, dark.onSecondaryContainer),
        tertiary = mix(light.tertiary, dark.tertiary),
        onTertiary = mix(light.onTertiary, dark.onTertiary),
        tertiaryContainer = mix(light.tertiaryContainer, dark.tertiaryContainer),
        onTertiaryContainer = mix(light.onTertiaryContainer, dark.onTertiaryContainer),
        background = mix(light.background, dark.background),
        onBackground = mix(light.onBackground, dark.onBackground),
        surface = mix(light.surface, dark.surface),
        onSurface = mix(light.onSurface, dark.onSurface),
        surfaceVariant = mix(light.surfaceVariant, dark.surfaceVariant),
        onSurfaceVariant = mix(light.onSurfaceVariant, dark.onSurfaceVariant),
        surfaceTint = mix(light.surfaceTint, dark.surfaceTint),
        inverseSurface = mix(light.inverseSurface, dark.inverseSurface),
        inverseOnSurface = mix(light.inverseOnSurface, dark.inverseOnSurface),
        error = mix(light.error, dark.error),
        onError = mix(light.onError, dark.onError),
        errorContainer = mix(light.errorContainer, dark.errorContainer),
        onErrorContainer = mix(light.onErrorContainer, dark.onErrorContainer),
        outline = mix(light.outline, dark.outline),
        outlineVariant = mix(light.outlineVariant, dark.outlineVariant),
        scrim = mix(light.scrim, dark.scrim),
        surfaceBright = mix(light.surfaceBright, dark.surfaceBright),
        surfaceDim = mix(light.surfaceDim, dark.surfaceDim),
        surfaceContainer = mix(light.surfaceContainer, dark.surfaceContainer),
        surfaceContainerHigh = mix(light.surfaceContainerHigh, dark.surfaceContainerHigh),
        surfaceContainerHighest = mix(light.surfaceContainerHighest, dark.surfaceContainerHighest),
        surfaceContainerLow = mix(light.surfaceContainerLow, dark.surfaceContainerLow),
        surfaceContainerLowest = mix(light.surfaceContainerLowest, dark.surfaceContainerLowest),
        primaryFixed = mix(light.primaryFixed, dark.primaryFixed),
        primaryFixedDim = mix(light.primaryFixedDim, dark.primaryFixedDim),
        onPrimaryFixed = mix(light.onPrimaryFixed, dark.onPrimaryFixed),
        onPrimaryFixedVariant = mix(light.onPrimaryFixedVariant, dark.onPrimaryFixedVariant),
        secondaryFixed = mix(light.secondaryFixed, dark.secondaryFixed),
        secondaryFixedDim = mix(light.secondaryFixedDim, dark.secondaryFixedDim),
        onSecondaryFixed = mix(light.onSecondaryFixed, dark.onSecondaryFixed),
        onSecondaryFixedVariant = mix(light.onSecondaryFixedVariant, dark.onSecondaryFixedVariant),
        tertiaryFixed = mix(light.tertiaryFixed, dark.tertiaryFixed),
        tertiaryFixedDim = mix(light.tertiaryFixedDim, dark.tertiaryFixedDim),
        onTertiaryFixed = mix(light.onTertiaryFixed, dark.onTertiaryFixed),
        onTertiaryFixedVariant = mix(light.onTertiaryFixedVariant, dark.onTertiaryFixedVariant),
    )
}

@Composable
private fun InfoItem(
    label: String,
    value: String,
    valueColor: Color = Color.Unspecified,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = valueColor,
        )
    }
}
