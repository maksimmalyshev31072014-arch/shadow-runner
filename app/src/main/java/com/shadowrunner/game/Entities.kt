package com.shadowrunner.game

import kotlin.math.PI

enum class SurfaceKind { FLAT, GAP, RAMP }

/** One contiguous piece of the neon highway in world coordinates. */
data class TrackPiece(
    val startX: Float,
    val length: Float,
    val y: Float,
    val endY: Float = y,
    val kind: SurfaceKind = SurfaceKind.FLAT
) {
    val endX: Float get() = startX + length
    fun heightAt(x: Float): Float {
        val t = ((x - startX) / length).coerceIn(0f, 1f)
        return y + (endY - y) * t
    }
}

enum class LoopState { IDLE, ACTIVE, DONE }

/** A vertical neon loop that can be ridden when approached on the ground. */
data class TrackLoop(
    val centerX: Float,
    val bottomY: Float,
    val radius: Float,
    var state: LoopState = LoopState.IDLE
) {
    val centerY: Float get() = bottomY - radius
    var arcTravel: Float = 0f
    val circumference: Float get() = (2f * PI * radius).toFloat()
}

data class Ring(
    val x: Float,
    val y: Float,
    var collected: Boolean = false,
    var bobPhase: Float = 0f
)

data class Spike(
    val x: Float,
    val y: Float,
    val width: Float,
    var broken: Boolean = false
)

enum class EnemyKind { ROBOT, DRONE, HEAVY }

data class Enemy(
    val x: Float,
    val baseY: Float,
    val kind: EnemyKind,
    var y: Float = baseY,
    var hp: Int = if (kind == EnemyKind.HEAVY) 2 else 1,
    var phase: Float = 0f,
    var hitFlash: Float = 0f,
    var dead: Boolean = false
)

data class Bullet(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    var life: Float = 1.1f
)

data class Shell(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var rotation: Float,
    var spin: Float,
    var life: Float = 1.2f
)

data class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val size: Float,
    val color: Int,
    var life: Float,
    val maxLife: Float,
    val gravity: Float = 0f,
    val streak: Boolean = false
)

data class FloatingText(
    var x: Float,
    var y: Float,
    val text: String,
    val color: Int,
    var life: Float = 0.9f
)

/** The dark hedgehog's physics and animation state. */
class Player {
    var x: Float = 0f
    var y: Float = 0f
    var vy: Float = 0f
    var onGround: Boolean = true
    var jumpsUsed: Int = 0
    var spinning: Boolean = false
    var spinTimer: Float = 0f
    var spinAngle: Float = 0f
    var runPhase: Float = 0f
    var shootFlash: Float = 0f
    var hurtFlash: Float = 0f
    var loop: TrackLoop? = null

    fun reset(x: Float, y: Float) {
        this.x = x
        this.y = y
        vy = 0f
        onGround = true
        jumpsUsed = 0
        spinning = false
        spinTimer = 0f
        spinAngle = 0f
        runPhase = 0f
        shootFlash = 0f
        hurtFlash = 0f
        loop = null
    }
}
