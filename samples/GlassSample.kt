package sample

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.themekit.honorglass.HonorGlassBackdrop
import com.themekit.honorglass.HonorGlassEngine
import com.themekit.honorglass.HonorSpringDrag

@Composable
fun GlassBarSample() {
    Box(modifier = Modifier.fillMaxWidth().height(64.dp)) {
        HonorGlassBackdrop(
            mode = HonorGlassEngine.MODE_LIQUID,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            cornerRadiusDp = 32f,
            interactive = true,
            followMaterial = false,
            selectedMaterial = false,
        )
    }
}

@Composable
fun SelectedGlassSample() {
    HonorGlassBackdrop(
        mode = HonorGlassEngine.MODE_LIQUID,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        cornerRadiusDp = 26f,
        interactive = true,
        selectedMaterial = true,
    )
}

@Composable
fun FollowGlassSample() {
    HonorGlassBackdrop(
        mode = HonorGlassEngine.MODE_LIQUID,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        cornerRadiusDp = 32f,
        interactive = true,
        followMaterial = true,
    )
}

/** 需要弹簧拖拽变形时，用原生 View 承载拖拽监听。 */
@Composable
fun SpringDragSample(view: android.view.View) {
    val spring = remember(view) {
        HonorSpringDrag.create(view, swapAxes = false) { _, _ -> }
    }
    DisposableEffect(spring) {
        onDispose { spring?.release() }
    }
}