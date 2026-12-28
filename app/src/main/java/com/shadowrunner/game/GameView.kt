package com.shadowrunner.game

import android.content.Context
import android.util.SparseIntArray
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView

/** SurfaceView host: owns the render thread and translates touch input to game actions. */
class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private val sfx = Sfx(context)
    private val engine = GameEngine(context, sfx)
    private val renderer = Renderer()
    private val pointerSides = SparseIntArray()
    private val lock = Any()

    private var gameThread: GameThread? = null
    private var scale = 1f
    private var offsetX = 0f

    init {
        holder.addCallback(this)
        isFocusable = true
        keepScreenOn = true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        synchronized(lock) {
            pointerSides.clear()
            engine.onRightUp()
        }
        val thread = GameThread(holder)
        gameThread = thread
        thread.start()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        synchronized(lock) {
            scale = height / GameConfig.VIRTUAL_HEIGHT
            engine.resize(width.toFloat(), height.toFloat())
            offsetX = (width - engine.viewW * scale) * 0.5f
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        val thread = gameThread ?: return
        thread.running = false
        var retries = 0
        while (thread.isAlive && retries < 20) {
            try {
                thread.join(50)
            } catch (_: InterruptedException) {
                break
            }
            retries++
        }
        gameThread = null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        when (action) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = if (action == MotionEvent.ACTION_DOWN) 0 else event.actionIndex
                val id = event.getPointerId(idx)
                val screenX = event.getX(idx)
                val screenY = event.getY(idx)
                val side = if (screenX < width * 0.5f) 0 else 1
                synchronized(lock) {
                    pointerSides.put(id, side)
                    if (engine.gameOver) {
                        engine.onRestartTap((screenX - offsetX) / scale, screenY / scale)
                    } else if (side == 0) {
                        engine.onLeftTap()
                    } else {
                        engine.onRightDown()
                    }
                }
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP,
            MotionEvent.ACTION_CANCEL -> {
                val idx = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) 0 else event.actionIndex
                val id = event.getPointerId(idx)
                synchronized(lock) {
                    if (pointerSides.get(id, -1) == 1) engine.onRightUp()
                    pointerSides.delete(id)
                    if (action == MotionEvent.ACTION_CANCEL) {
                        pointerSides.clear()
                        engine.onRightUp()
                    }
                }
            }
        }
        return true
    }

    fun destroy() {
        surfaceDestroyed(holder)
        sfx.release()
    }

    private inner class GameThread(private val surfaceHolder: SurfaceHolder) : Thread("shadow-runner-loop") {
        @Volatile
        var running = true

        override fun run() {
            var lastTime = System.nanoTime()
            while (running) {
                val canvas = try {
                    surfaceHolder.lockCanvas()
                } catch (_: Exception) {
                    break
                } ?: break
                val now = System.nanoTime()
                val dt = (now - lastTime) / 1_000_000_000f
                lastTime = now
                try {
                    synchronized(surfaceHolder) {
                        synchronized(lock) {
                            engine.update(dt)
                            canvas.save()
                            canvas.translate(offsetX, 0f)
                            canvas.scale(scale, scale)
                            renderer.render(canvas, engine, now / 1_000_000_000f)
                            canvas.restore()
                        }
                    }
                } catch (_: Exception) {
                    // Surface may be destroyed mid-frame; the loop exits on the next lockCanvas.
                } finally {
                    try {
                        surfaceHolder.unlockCanvasAndPost(canvas)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }
}
