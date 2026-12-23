# Honor Glass SDK 1.0.0（荣耀流光通透）

荣耀原生流光通透 / 液态玻璃（MagicOS 11 / HnVisualEffectLayout）封装 SDK，独立于具体应用。

## 包内文件

- `dist/honor-glass-sdk-1.0.0.aar`：可直接集成的 AAR
- `glass-sdk/src/`：Kotlin / Java 源码与资源加载逻辑
- `glass-sdk/consumer-rules.pro`：AAR 已内置的混淆保留规则备份
- `samples/GlassSample.kt`：接入示例

## 从源码构建

```bash
gradle :glass-sdk:bundleReleaseAar
```

构建环境：Gradle 9.9.3、Android Gradle Plugin 9.5.3、Kotlin 2.5.0。

## 环境要求

- `minSdk` 26，`compileSdk` 37.2（`release(37) { minorApiLevel = 2 }`）
- Android Gradle Plugin 9.5.3 / Kotlin 2.5.0 下验证通过
- 需要 Compose：`androidx.compose.runtime`、`androidx.compose.foundation`、`androidx.compose.ui`
- 必须额外加入：`androidx.dynamicanimation:dynamicanimation:1.0.0`
- 仅荣耀 MagicOS 设备可用原生效果；其他设备会自动走 `fallbackColor` 回退

## Gradle 接入

```kotlin
dependencies {
    implementation(files("libs/honor-glass-sdk-1.0.0.aar"))
    implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
}
```

AAR 内已经包含 3 个资产文件（`honor_transparency.dex`、`honor_follow_repo.dex`、`honor_selected_repo.dex`）及 `androidx.core.graphics` 桩类，宿主无需再手动拷贝；不要删除或改名 `assets/` 下的 dex。AAR 的 `proguard.txt` 已随包自动生效，开启 R8 时请保留。

## 公开接口

### `HonorGlassBackdrop`（Composable）

```kotlin
HonorGlassBackdrop(
    mode = HonorGlassEngine.MODE_LIQUID, // MODE_LIQUID=0, MODE_FROSTED=1, MODE_OFF=2
    modifier = Modifier,
    cornerRadiusDp = 32f,
    interactive = true,
    followMaterial = false,
    selectedMaterial = false,
    fallbackColor = 0xCC1B1F2A.toInt(),
    onNativeViewReady = {},
)
```

- `followMaterial = true`：使用跟随指示器的原生材质（FLOATING / LIQUID / HIGH_LIGHT / OUTER_SHADOW）
- `selectedMaterial = true`：使用选中指示器的 BLUR + FILL 材质
- 两者都不过传时为底栏本体材质

### `HonorGlassEngine`

- `HonorGlassEngine.get(context)`：全局单例
- `engine.isLoaded`：原生荣耀透明 SDK 是否加载成功
- `engine.lastError`：加载/应用失败原因
- `engine.createLayout(cornerRadiusPx)` / `engine.apply(...)`：需要自行管理原生 View 时使用
- `apply()` 必须在主线程、View 已 attach 后调用

### `HonorSpringDrag`

- `HonorSpringDrag.create(view, swapAxes = false) { scaleX, scaleY -> ... }`：桥接荣耀 framework 的 `HnSpringDragAnimation` 弹簧拖拽变形
- 设备不支持时返回 `null`，调用方应自行回退
- `swapAxes = true` 时可把横向变形映射到纵向（用于竖向侧边栏）
- 用完调用 `release()`

## 已验证项

- AAR 以本地依赖方式被独立应用工程引用并成功完成 `assembleRelease`
- 打包后的 APK 包含全部 3 个 dex 资产与 SDK 类
- AAR 清单 `minSdk 26`，consumer `proguard.txt` 保留 SDK、仓库类与桩类