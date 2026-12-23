package com.themekit.honorglass

import android.util.Log
import android.view.MotionEvent
import android.view.View
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Reflection bridge to Honor's framework spring-drag deformation helper
 * (com.hihonor.android.vieweffect.effects.algorithm.HnSpringDragAnimation), the same
 * animation that drives the stretching of MagicOS's follow indicator while dragging.
 *
 * If the class is unavailable (non-Honor device / blocked hidden API) create() returns null
 * and the caller falls back to its own deformation approximation.
 */
class HonorSpringDrag private constructor(
    private val instance: Any,
    private val onTouchMethod: Method,
    private val getConfigMethod: Method,
    private val setConfigMethod: Method,
    private val moveVelocityIndex: Int,
    private val scaleMinIndex: Int,
    private val destroyMethod: Method?,
    private val swapAxes: Boolean = false,
) {
    fun onTouch(event: MotionEvent) {
        try {
            if (swapAxes) {
                // Feeding x=event.y / y=event.x makes Honor's horizontal spring-drag
                // deformation respond to vertical movement instead.
                val swapped = MotionEvent.obtain(
                    event.downTime,
                    event.eventTime,
                    event.actionMasked,
                    event.y,
                    event.x,
                    event.metaState,
                )
                try {
                    onTouchMethod.invoke(instance, swapped)
                } finally {
                    swapped.recycle()
                }
            } else {
                onTouchMethod.invoke(instance, event)
            }
        } catch (_: Throwable) {
        }
    }

    fun setScaleMinimumVisibleChange(value: Float) = setConfigValue(scaleMinIndex, value)

    fun setMoveVelocityFactor(value: Float) = setConfigValue(moveVelocityIndex, value)

    private fun setConfigValue(index: Int, value: Float) {
        try {
            val config = getConfigMethod.invoke(instance) as? FloatArray ?: return
            if (index in config.indices && config[index] != value) {
                config[index] = value
                setConfigMethod.invoke(instance, config)
            }
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try {
            destroyMethod?.invoke(instance)
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val TAG = "HonorSpringDrag"
        private const val DRAG_CLASS =
            "com.hihonor.android.vieweffect.effects.algorithm.HnSpringDragAnimation"
        private const val LISTENER_CLASS =
            "com.hihonor.android.vieweffect.effects.algorithm.HnOnAnimationPropertyListener"
        private const val CONFIG_CLASS =
            "com.hihonor.android.vieweffect.effects.algorithm.HnSpringDragAnimation\$Config"
        private const val SCALE_MIN_VISIBLE_CHANGE = 0.009f

        fun create(
            view: View,
            swapAxes: Boolean = false,
            onScale: (Float, Float) -> Unit,
        ): HonorSpringDrag? {
            return try {
                val listenerClass = Class.forName(LISTENER_CLASS)
                val dragClass = Class.forName(DRAG_CLASS)
                var nativeScaleX = 1f
                var nativeScaleY = 1f
                fun emit() {
                    if (swapAxes) onScale(nativeScaleY, nativeScaleX)
                    else onScale(nativeScaleX, nativeScaleY)
                }
                val listener = Proxy.newProxyInstance(
                    listenerClass.classLoader,
                    arrayOf(listenerClass),
                ) { _, method, args ->
                    when (method.name) {
                        "onScaleX" -> {
                            (args?.getOrNull(0) as? Number)?.let {
                                nativeScaleX = it.toFloat()
                                emit()
                            }
                        }
                        "onScaleY" -> {
                            (args?.getOrNull(0) as? Number)?.let {
                                nativeScaleY = it.toFloat()
                                emit()
                            }
                        }
                    }
                    null
                }
                val instance = dragClass
                    .getConstructor(View::class.java, listenerClass)
                    .newInstance(view, listener)!!
                val getConfig = dragClass.getDeclaredMethod("getConfig").apply { isAccessible = true }
                val setConfig = dragClass
                    .getDeclaredMethod("setConfig", FloatArray::class.java)
                    .apply { isAccessible = true }
                val configClass = try {
                    Class.forName(CONFIG_CLASS)
                } catch (_: Throwable) {
                    null
                }
                val moveIndex = configClass?.staticInt("INDEX_MOVE_VELOCITY_FACTOR", 13) ?: 13
                val scaleIndex =
                    configClass?.staticInt("INDEX_SCALE_MINIMUM_VISIBLE_CHANGE", 12) ?: 12
                val destroy = try {
                    dragClass.getDeclaredMethod("onDestroy").apply { isAccessible = true }
                } catch (_: Throwable) {
                    null
                }
                val helper = HonorSpringDrag(
                    instance = instance,
                    onTouchMethod = dragClass.getMethod("onTouch", MotionEvent::class.java),
                    getConfigMethod = getConfig,
                    setConfigMethod = setConfig,
                    moveVelocityIndex = moveIndex,
                    scaleMinIndex = scaleIndex,
                    destroyMethod = destroy,
                    swapAxes = swapAxes,
                )
                helper.setScaleMinimumVisibleChange(SCALE_MIN_VISIBLE_CHANGE)
                Log.i(TAG, "HnSpringDragAnimation ready")
                helper
            } catch (t: Throwable) {
                Log.w(TAG, "HnSpringDragAnimation unavailable: ${t.javaClass.simpleName}: ${t.message}")
                null
            }
        }

        private fun Class<*>.staticInt(name: String, fallback: Int): Int {
            return try {
                val field = getDeclaredField(name).apply { isAccessible = true }
                field.getInt(null)
            } catch (_: Throwable) {
                fallback
            }
        }
    }
}