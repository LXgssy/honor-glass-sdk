package com.themekit.honorglass

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.View
import android.view.ViewGroup
import dalvik.system.DexClassLoader
import java.io.File
import java.io.FileOutputStream
import java.lang.reflect.Proxy
import java.util.WeakHashMap

/**
 * Loads the Honor transparency SDK (extracted from a MagicOS 11 app) from assets with a
 * DexClassLoader and applies HnGlassEffect to a runtime-created HnVisualEffectLayout.
 */
class HonorGlassEngine(private val context: Context) {
    companion object {
        private const val TAG = "HonorGlassEngine"
        const val MODE_LIQUID = 0
        const val MODE_FROSTED = 1
        const val MODE_OFF = 2

        @Volatile
        private var instance: HonorGlassEngine? = null

        fun get(context: Context): HonorGlassEngine =
            instance ?: synchronized(this) {
                instance ?: HonorGlassEngine(context.applicationContext).also { instance = it }
            }
    }

    private var loader: DexClassLoader? = null
    private var layoutClass: Class<*>? = null
    private var effectClass: Class<*>? = null
    private var visualEffectClass: Class<*>? = null
    private var materialTypeClass: Class<*>? = null
    private var sceneTypeClass: Class<*>? = null
    private var widgetSizeClass: Class<*>? = null
    private var blurHelperClass: Class<*>? = null
    private var followRepoClass: Class<*>? = null
    private var selectedRepoClass: Class<*>? = null
    private var baseRepoClass: Class<*>? = null
    private var animatorRepoClass: Class<*>? = null

    private data class AppliedState(
        val mode: Int,
        val radiusPx: Float,
        val interactive: Boolean,
        val followMaterial: Boolean,
        val selectedMaterial: Boolean = false,
    )

    var lastError: String = ""
        private set
    private val appliedStates = WeakHashMap<View, AppliedState>()
    val isLoaded: Boolean get() = layoutClass != null

    init {
        try {
            val out = File(context.codeCacheDir, "honor_transparency_v2.dex")
            val bytes = context.assets.open("honor_transparency.dex").use { it.readBytes() }
            if (!out.exists() || out.length() != bytes.size.toLong()) {
                if (out.exists()) {
                    out.setWritable(true)
                    out.delete()
                }
                FileOutputStream(out).use { it.write(bytes) }
            }
            // Android 14+ rejects DexClassLoader on writable dex files (SecurityException).
            if (out.canWrite()) out.setReadOnly()
            // Custom material repo for the follow indicator (ported from Honor Reader).
            val followOut = File(context.codeCacheDir, "honor_follow_repo_v15.dex")
            val followBytes = context.assets.open("honor_follow_repo.dex").use { it.readBytes() }
            if (!followOut.exists() || followOut.length() != followBytes.size.toLong()) {
                if (followOut.exists()) {
                    followOut.setWritable(true)
                    followOut.delete()
                }
                FileOutputStream(followOut).use { it.write(followBytes) }
            }
            if (followOut.canWrite()) followOut.setReadOnly()
            val selectedOut = File(context.codeCacheDir, "honor_selected_repo_v1.dex")
            val selectedBytes = context.assets.open("honor_selected_repo.dex").use { it.readBytes() }
            if (!selectedOut.exists() || selectedOut.length() != selectedBytes.size.toLong()) {
                if (selectedOut.exists()) {
                    selectedOut.setWritable(true)
                    selectedOut.delete()
                }
                FileOutputStream(selectedOut).use { it.write(selectedBytes) }
            }
            if (selectedOut.canWrite()) selectedOut.setReadOnly()
            val opt = File(context.codeCacheDir, "honor_transparency_opt").apply { mkdirs() }
            val dexPath = out.absolutePath + File.pathSeparator + followOut.absolutePath + File.pathSeparator + selectedOut.absolutePath
            val dl = DexClassLoader(dexPath, opt.absolutePath, null, context.classLoader)
            loader = dl
            layoutClass = dl.loadClass("com.hihonor.uikit.transparency.api.HnVisualEffectLayout")
            effectClass = dl.loadClass("com.hihonor.uikit.transparency.api.HnGlassEffect")
            visualEffectClass = dl.loadClass("com.hihonor.uikit.transparency.api.HnVisualEffect")
            materialTypeClass = dl.loadClass("com.hihonor.uikit.transparency.api.HnMaterialType")
            sceneTypeClass = dl.loadClass("com.hihonor.uikit.transparency.api.HnSceneType")
            widgetSizeClass = dl.loadClass("com.hihonor.uikit.transparency.api.HnWidgetSize")
            blurHelperClass = dl.loadClass("u5.b")
            followRepoClass = dl.loadClass("com.themekit.honorglasstest.FollowGlassRepo")
            selectedRepoClass = dl.loadClass("com.themekit.honorglasstest.SelectedGlassRepo")
            baseRepoClass = dl.loadClass("com.themekit.honorglasstest.BaseBarGlassRepo")
            animatorRepoClass = dl.loadClass("com.hihonor.uikit.transparency.data.repo.highgrade.animator.BaseAnimatorParamsRepo")
            Log.i(TAG, "Honor transparency SDK loaded")
        } catch (t: Throwable) {
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, "load SDK failed", t)
        }
    }

    /** Creates an HnVisualEffectLayout, or null when the SDK is unavailable. */
    fun createLayout(cornerRadiusPx: Float): View? {
        val lc = layoutClass ?: return null
        return try {
            val v = lc.getConstructor(Context::class.java).newInstance(context) as View
            if (v is ViewGroup) {
                v.clipChildren = false
                v.clipToOutline = false
            }
            setCornerRadius(v, cornerRadiusPx, true)
            v
        } catch (t: Throwable) {
            lastError = "createLayout: ${rootCause(t).javaClass.simpleName}: ${rootCause(t).message}"
            Log.e(TAG, "create layout failed", t)
            null
        }
    }

    fun setCornerRadius(view: View, radiusPx: Float, clip: Boolean) {
        val lc = layoutClass ?: return
        try {
            lc.getMethod("setCornerRadiusWithClipChildren", Float::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
                .invoke(view, radiusPx, clip)
            lc.getMethod("setRadius", Int::class.javaPrimitiveType).invoke(view, radiusPx.toInt())
        } catch (t: Throwable) {
            Log.w(TAG, "setCornerRadius failed", t)
        }
    }

    /**
     * Applies the native glass effect. mode: 0 = LIQUID_GLASS, 1 = FROSTED_GLASS, 2 = off.
     * Must be called on the main thread after the view is attached.
     */
    fun apply(
        view: View,
        mode: Int,
        cornerRadiusPx: Float,
        interactive: Boolean = true,
        followMaterial: Boolean = false,
        selectedMaterial: Boolean = false,
    ): Boolean {
        val lc = layoutClass ?: return false.also { lastError = "SDK 未加载: $lastError" }
        val ec = effectClass ?: return false
        val vec = visualEffectClass ?: return false
        val cached = appliedStates[view]
        if (lastError.isEmpty() && cached != null && cached.mode == mode &&
            cached.radiusPx == cornerRadiusPx && cached.interactive == interactive &&
            cached.followMaterial == followMaterial && cached.selectedMaterial == selectedMaterial
        ) {
            return true
        }
        try {
            if (mode == MODE_OFF) {
                lc.getMethod("setVisualEffect", vec).invoke(view, null)
                view.background = GradientDrawable().apply {
                    setColor(0x991B1F2A.toInt())
                    cornerRadius = cornerRadiusPx
                    setStroke((1 * context.resources.displayMetrics.density).toInt(), 0x55FFFFFF)
                }
                appliedStates[view] = AppliedState(mode, cornerRadiusPx, interactive, followMaterial, selectedMaterial)
                lastError = ""
                return true
            }
            view.background = null
            setCornerRadius(view, cornerRadiusPx, true)
            val matName = if (mode == MODE_LIQUID) "LIQUID_GLASS" else "FROSTED_GLASS"
            val material = java.lang.Enum.valueOf(materialTypeClass as Class<out Enum<*>>, matName)
            // Base bar mirrors Honor Music's normal-page bottom bar: GENERAL + SMALL widget.
            // Follow / selected indicators keep the original IMMERSIVE + BIG setup.
            val sceneName = if (followMaterial || selectedMaterial) "IMMERSIVE" else "GENERAL"
            val scene = java.lang.Enum.valueOf(sceneTypeClass as Class<out Enum<*>>, sceneName)
            val effect = ec.getConstructor(materialTypeClass, sceneTypeClass).newInstance(material, scene)
            ec.getMethod("setInteractive", Boolean::class.javaPrimitiveType).invoke(effect, interactive)
            ec.getMethod("setFollowSystemSettings", Boolean::class.javaPrimitiveType).invoke(effect, false)
            ec.getMethod("setSkipRenderLayer", Boolean::class.javaPrimitiveType).invoke(effect, true)
            ec.getMethod("setTransparencyLevel", Float::class.javaPrimitiveType).invoke(effect, -1f)
            try {
                val widgetName = if (followMaterial || selectedMaterial) "BIG" else "SMALL"
                ec.getMethod("setWidgetSize", widgetSizeClass)
                    .invoke(effect, java.lang.Enum.valueOf(widgetSizeClass as Class<out Enum<*>>, widgetName))
            } catch (_: Throwable) {}
            if (followMaterial) {
                configureMaterial(effect, view, followRepoClass!!)
            } else if (selectedMaterial) {
                configureMaterial(effect, view, selectedRepoClass!!)
            } else {
                configureMaterial(effect, view, baseRepoClass!!)
            }
            lc.getMethod("setVisualEffect", vec).invoke(view, effect)
            if (followMaterial) {
                restrictEffects(vec, effect, listOf("FLOATING", "LIQUID", "HIGH_LIGHT", "OUTER_SHADOW"))
            } else if (selectedMaterial) {
                restrictToBlurFill(vec, effect)
            }
            lc.getMethod("setRadius", Int::class.javaPrimitiveType).invoke(view, cornerRadiusPx.toInt())
            // HnVisualEffectLayout forwards touch events to the style engine only when clickable.
            view.isClickable = interactive
            try {
                blurHelperClass?.getMethod("c", Int::class.javaPrimitiveType, Array<View>::class.java)
                    ?.invoke(null, 0, arrayOf(view))
            } catch (t: Throwable) {
                Log.w(TAG, "blur mode helper failed", t)
            }
            appliedStates[view] = AppliedState(mode, cornerRadiusPx, interactive, followMaterial, selectedMaterial)
            lastError = ""
            Log.i(TAG, "Applied Honor glass: $matName interactive=$interactive follow=$followMaterial selected=$selectedMaterial")
            return true
        } catch (t: Throwable) {
            val c = rootCause(t)
            lastError = "${c.javaClass.simpleName}: ${c.message}"
            Log.e(TAG, "apply glass failed", t)
            return false
        }
    }

    /**
     * Swaps the effect's style repo creator to FollowGlassRepo before the style is built.
     * The repo params match 我的荣耀's FollowIndicatorFrostedHighGradeParamsRepo
     * (neutral mask, minimal depth/refraction, thin rim highlight, soft shadow).
     */
    private fun configureMaterial(effect: Any, view: View, repoClass: Class<*>) {
        val baseClass = effect.javaClass.superclass ?: return
        val layoutField = baseClass.getDeclaredField("e").apply { isAccessible = true }
        layoutField.set(effect, view)
        val initMediator = baseClass.getDeclaredMethod("o", Context::class.java).apply { isAccessible = true }
        initMediator.invoke(effect, context)
        val mediatorField = baseClass.getDeclaredField("f").apply { isAccessible = true }
        val mediator = mediatorField.get(effect) ?: return
        val styleConfig = mediator.javaClass.getMethod("a").invoke(mediator) ?: return
        val repoInterface = loader!!.loadClass(
            "com.hihonor.uikit.transparency.data.repo.creators.IRepoCreator"
        )
        val proxy = Proxy.newProxyInstance(
            repoInterface.classLoader,
            arrayOf(repoInterface),
        ) { _, method, args ->
            when (method.name) {
                "f" -> {
                    Log.i(TAG, "repo proxy f called")
                    val scenes = (args?.getOrNull(0) as? Int) ?: 0
                    repoClass.getConstructor(Int::class.javaPrimitiveType).newInstance(scenes)
                }
                "c" -> {
                    val scenes = (args?.getOrNull(0) as? Int) ?: 0
                    animatorRepoClass?.getConstructor(Int::class.javaPrimitiveType)?.newInstance(scenes)
                }
                else -> null
            }
        }
        val withRepo = styleConfig.javaClass.methods.first { it.name == "withRepoCreator" }
        withRepo.invoke(styleConfig, proxy)
        styleConfig.javaClass.getMethod("build").invoke(styleConfig)
    }

    /**
     * Restricts the selected indicator style to BLUR + FILL, matching Honor Reader's
     * HnSelectedIndicator.initMaterialEffects([BLUR, FILL]).
     */
    private fun restrictToBlurFill(visualEffectClass: Class<*>, effect: Any) {
        val style = visualEffectClass.getMethod("getViewStyle").invoke(effect) ?: return
        val effectTypeClass = loader!!.loadClass(
            "com.hihonor.uikit.transparency.effect.ViewEffectType"
        )
        val constants = effectTypeClass.enumConstants?.associateBy {
            (it as Enum<*>).name
        } ?: return
        val list = ArrayList<Any>()
        constants["BLUR"]?.let { list.add(it) }
        constants["FILL"]?.let { list.add(it) }
        style.javaClass.getMethod("initMaterialEffects", ArrayList::class.java).invoke(style, list)
    }

    private fun restrictEffects(visualEffectClass: Class<*>, effect: Any, names: List<String>) {
        val style = visualEffectClass.getMethod("getViewStyle").invoke(effect) ?: return
        val effectTypeClass = loader!!.loadClass(
            "com.hihonor.uikit.transparency.effect.ViewEffectType"
        )
        val constants = effectTypeClass.enumConstants?.associateBy {
            (it as Enum<*>).name
        } ?: return
        val list = ArrayList<Any>()
        for (n in names) constants[n]?.let { list.add(it) }
        style.javaClass.getMethod("initMaterialEffects", ArrayList::class.java).invoke(style, list)
    }

    private fun rootCause(t: Throwable): Throwable {
        var c = t
        while (c.cause != null && c.cause !== c) c = c.cause!!
        return c
    }
}
