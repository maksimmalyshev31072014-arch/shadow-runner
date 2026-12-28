package com.shadowrunner.game

import android.content.Context
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent
import kotlin.math.abs

class GameGLSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    val renderer: GameRenderer = GameRenderer(context)

    private var lookPointerId = -1
    private var lastX = 0f
    private var lastY = 0f
    private val sensitivity = 0.18f

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Only use touches on the left 60% of the view for camera look.
        // Right side is for UI buttons (but buttons will consume their own events; this is a fallback).
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val x = event.getX(index)
                if (lookPointerId == -1 && x < width * 0.65f) {
                    lookPointerId = event.getPointerId(index)
                    lastX = x
                    lastY = event.getY(index)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (lookPointerId != -1) {
                    val idx = event.findPointerIndex(lookPointerId)
                    if (idx >= 0) {
                        val x = event.getX(idx)
                        val y = event.getY(idx)
                        val dx = x - lastX
                        val dy = y - lastY
                        lastX = x
                        lastY = y
                        // Update yaw/pitch on renderer (volatile fields)
                        renderer.yaw += dx * sensitivity
                        renderer.pitch -= dy * sensitivity
                        renderer.pitch = clamp(renderer.pitch, -70f, 70f)
                        // normalize yaw
                        if (renderer.yaw > 360f) renderer.yaw -= 360f
                        if (renderer.yaw < -360f) renderer.yaw += 360f
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                if (id == lookPointerId) {
                    // Try to find another pointer on left side to continue looking
                    lookPointerId = -1
                    for (i in 0 until event.pointerCount) {
                        if (i == index) continue
                        val x = event.getX(i)
                        if (x < width * 0.65f) {
                            lookPointerId = event.getPointerId(i)
                            lastX = x
                            lastY = event.getY(i)
                            break
                        }
                    }
                }
            }
        }
        return true
    }

    fun resetLook() {
        renderer.yaw = 0f
        renderer.pitch = 0f
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        try { Sfx.release() } catch (_: Throwable) {}
    }
}
