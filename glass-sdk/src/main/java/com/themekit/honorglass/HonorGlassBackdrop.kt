package com.themekit.honorglass

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Native Honor glass surface used as the floating bar's background.
 * The HnVisualEffectLayout is created at runtime from the embedded transparency SDK.
 */
@Composable
fun HonorGlassBackdrop(
    mode: Int,
    modifier: Modifier = Modifier,
    cornerRadiusDp: Float = 32f,
    interactive: Boolean = true,
    followMaterial: Boolean = false,
    selectedMaterial: Boolean = false,
    fallbackColor: Int = 0xCC1B1F2A.toInt(),
    onNativeViewReady: (View?) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val radiusPx = with(density) { cornerRadiusDp.dp.toPx() }
    val shape = remember(cornerRadiusDp) { RoundedCornerShape(cornerRadiusDp.dp) }
    val engine = remember { HonorGlassEngine.get(context) }
    var applied by remember { mutableStateOf(false) }

    if (!engine.isLoaded) {
        LaunchedEffect(Unit) { onNativeViewReady(null) }
        Box(modifier = modifier.background(Color(fallbackColor), shape))
        return
    }
    val nativeView: View = remember {
        engine.createLayout(radiusPx) ?: FrameLayout(context)
    }
    LaunchedEffect(nativeView, applied, mode) {
        onNativeViewReady(
            if (engine.isLoaded && applied && mode != HonorGlassEngine.MODE_OFF) nativeView else null
        )
    }
    DisposableEffect(nativeView) {
        onDispose { onNativeViewReady(null) }
    }
    AndroidView(
        factory = { nativeView },
        modifier = modifier,
        update = { v ->
            applied = engine.apply(v, mode, radiusPx, interactive, followMaterial, selectedMaterial)
            if (!applied) {
                v.background = GradientDrawable().apply {
                    setColor(fallbackColor)
                    cornerRadius = radiusPx
                    setStroke((1 * density.density).toInt(), 0x66FFFFFF)
                }
            }
        }
    )
}