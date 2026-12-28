package com.shadowrunner.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.min
import kotlin.math.abs

class Player {
    var x: Float = 0f
        private set
    var y: Float = 0f
        private set
    var vx: Float = 0f
        private set
    var vy: Float = 0f
        private set
    var rotation: Float = 0f
        private set
    var isRolling: Boolean = false
        private set
    var rollTime: Float = 0f
        private set
    val width: Float = 50f
    val height: Float = 60f
    var isDoubleJump: Boolean = true
        set

    private val bodyPath = Path()
    private val spikeColor = android.graphics.Color.parseColor("#AA0033")
    private val bodyColor = android.graphics.Color.parseColor("#000000")
    private val gloveColor = android.graphics.Color.WHITE
    private val bootColor = android.graphics.Color.parseColor("#AA0000")
    private val gunBlackColor = android.graphics.Color.parseColor("#1a1a1a")
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun init(x: Float, y: Float) {
        this.x = x
        this.y = y
        this.vx = 0f
        this.vy = 0f
        this.rotation = 0f
        this.isRolling = false
        this.rollTime = 0f
    }

    fun update(dt: Float) {
        // Гравитация
        val gravity = 980f
        vy += gravity * dt

        // Ограничение скорости по вертикали
        val maxFallSpeed = 800f
        vy = min(vy, maxFallSpeed)

        // Двойной отскок от земли
        if (y > 480f) {
            y = 480f
            vy = 0f
            if (rollTime > 0) {
                rollTime = 0f
                isRolling = false
            }
        }

        // Применить движение
        x += vx * dt
        y += vy * dt

        // Поворот при движении вперёд
        if (vx != 0f && vy < 50f) {
            rotation = min(max(rotation + vx * dt, -45f), 45f)
        } else if (!isRolling) {
            rotation = min(max(rotation * 0.9f, -10f), 10f)
        }

        // Кручение
        if (isRolling) {
            rotation = 90f
            rollTime -= dt
            if (rollTime <= 0) {
                isRolling = false
            }
        }

        // Фрикция для горизонтального движения
        vx *= 0.95f
    }

    fun jump(isDouble: Boolean) {
        if (y >= 480f) {
            vy = -550f
        } else if (isDouble && isDoubleJump) {
            vy = -450f
            isDoubleJump = false
        }
    }

    fun startRoll(isDouble: Boolean) {
        if (y >= 480f) {
            isRolling = true
            rollTime = if (isDouble) 0.8f else 0.5f
            isDoubleJump = false
        }
    }

    fun move(dx: Float, dy: Float) {
        vx += dx
        vy += dy
    }

    fun getGunX(): Float {
        return x + width / 2
    }

    fun getGunY(): Float {
        return y + height * 0.4f
    }

    fun draw(canvas: Canvas, gameTime: Double) {
        canvas.save()

        val cx = x + width / 2
        val cy = y + height / 2

        canvas.translate(cx, cy)
        canvas.rotate(rotation)

        // Тело ежа
        paint.color = bodyColor
        paint.style = Paint.Style.FILL

        // Основная форма тела
        bodyPath.reset()
        bodyPath.moveTo(-width / 2, -height / 4)
        bodyPath.lineTo(width / 2, -height / 4)
        bodyPath.lineTo(width / 2, height / 4)
        bodyPath.lineTo(-width / 2, height - height / 4)
        canvas.drawPath(bodyPath, paint)

        // Иглы
        val numSpikes = 10
        val spikeSize = 8f
        for (i in 0 until numSpikes) {
            val angle = (i * 360f / numSpikes) * Math.PI / 180f
            val sx = Math.cos(angle) * (width / 2 + spikeSize)
            val sy = Math.sin(angle) * (width / 2 + spikeSize / 2)
            val ex = Math.cos(angle) * (width / 2)
            val ey = Math.sin(angle) * (width / 2)

            paint.color = if (i < 3) spikeColor else bodyColor

            canvas.drawLine(-(width / 2 + spikeSize), (i % 3) * 10f - 5f,
                          sx, sy, paint)

            canvas.drawLine(-sx, -sy,
                          -(width / 2 + spikeSize), (i % 3) * 10f - 5f, paint)
        }

        // Красная полоса на иглах
        paint.color = spikeColor
        canvas.drawRect(-width / 2 - 8, -10f, -width / 2 + 8, 10f, paint)

        // Руки (мятые перчатки)
        paint.color = gloveColor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 10f
        canvas.drawLine(-width / 2 + 5, -height / 6, -width / 4, 0f, paint)
        canvas.drawCircle(-width / 4, 0f, 12f, paint)
        canvas.drawLine(width / 4, 0f, width / 2 - 5, -height / 5, paint)
        canvas.drawCircle(width / 2 - 5, -height / 5, 12f, paint)

        // Ракетные ботинки
        paint.color = bootColor
        paint.style = Paint.Style.FILL
        canvas.drawOval(-width / 2 + 10, height - 15f, -width / 2 + 25, height - 8, paint)
        canvas.drawOval(width / 2 - 25, height - 15f, width / 2 - 10, height - 8, paint)

        // Пламя из ботинок
        val flameTime = System.currentTimeMillis() / 50f
        paint.color = when {
            flameTime % 2 == 0f -> android.graphics.Color.parseColor("#FF4500")
            flameTime % 2 == 1f -> android.graphics.Color.parseColor("#FFD700")
            else -> android.graphics.Color.parseColor("#FFA500")
        }
        val flip = if (vx > 0f) 0f else 1f
        paint.style = Paint.Style.FILL
        canvas.save()
        canvas.scale(flip, 1f)
        canvas.drawOval(2f, height - 8f, 25f + Math.sin(flameTime) * 5f, height - 5f, paint)
        canvas.drawOval(-12f - Math.sin(flameTime) * 3f, height - 8f, -25f, height - 5f, paint)
        canvas.restore()

        // Автомат Калашникова
        paint.color = gunBlackColor
        paint.style = Paint.Style.FILL
        val gunX = width / 2 - 15
        val gunY = -height / 6
        val gunLength = 30f
        val gunWidth = 6f

        canvas.save()
        if (vx < 0f) canvas.scale(-1f, 1f)

        // Ствол
        canvas.drawRect(gunX, gunY - gunWidth / 2, gunX + gunLength, gunY + gunWidth / 2, paint)

        // Приклад
        canvas.save()
        canvas.rotate(-30f)
        canvas.drawRect(gunX - 8f, gunY + 3, gunX, gunY + gunWidth + 6, paint)
        canvas.restore()

        // Цевье
        canvas.save()
        canvas.rotate(20f)
        canvas.drawRect(gunX + gunLength - 4f, gunY + gunWidth / 2 - 1f,
                      gunX + gunLength + 8f, gunY + gunWidth / 2 + 5f, paint)
        canvas.restore()

        canvas.restore()

        canvas.restore()
    }
}
