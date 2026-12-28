package com.shadowrunner.game

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedurally builds the neon highway ahead of the camera:
 * flat stretches, launch ramps, gaps, spike traps, loops, rings and enemies.
 */
class WorldGenerator(private val seed: Int = Random.nextInt()) {
    private val rng = Random(seed)
    private var cursor = 0f
    private var lastPattern = -1

    val pieces = ArrayList<TrackPiece>()
    val loops = ArrayList<TrackLoop>()
    val rings = ArrayList<Ring>()
    val spikes = ArrayList<Spike>()
    val enemies = ArrayList<Enemy>()

    fun reset() {
        pieces.clear()
        loops.clear()
        rings.clear()
        spikes.clear()
        enemies.clear()
        cursor = 0f
        lastPattern = -1
        // Safe starting runway
        addFlat(1400f)
        addRingLine(420f, 6, 68f, GameConfig.GROUND_Y - 62f)
    }

    fun generateUntil(targetX: Float) {
        while (cursor < targetX) {
            val difficulty = (cursor / 16000f).coerceIn(0f, 1f)
            var pattern = rng.nextInt(5)
            if (pattern == lastPattern) pattern = (pattern + 1 + rng.nextInt(4)) % 5
            lastPattern = pattern
            when (pattern) {
                0 -> flatSection(difficulty)
                1 -> rampSection(difficulty)
                2 -> gapSection(difficulty)
                3 -> spikeSection(difficulty)
                4 -> loopSection(difficulty)
            }
        }
    }

    fun prune(cameraX: Float) {
        val cutoff = cameraX - 400f
        while (pieces.isNotEmpty() && pieces[0].endX < cutoff) pieces.removeAt(0)
        while (loops.isNotEmpty() && loops[0].centerX + loops[0].radius < cutoff) loops.removeAt(0)
        while (rings.isNotEmpty() && (rings[0].x < cutoff || rings[0].collected)) {
            if (rings[0].x < cutoff) rings.removeAt(0) else break
        }
        while (spikes.isNotEmpty() && (spikes[0].x + spikes[0].width < cutoff || spikes[0].broken)) {
            if (spikes[0].x + spikes[0].width < cutoff) spikes.removeAt(0) else break
        }
        while (enemies.isNotEmpty() && (enemies[0].x < cutoff || enemies[0].dead)) {
            if (enemies[0].x < cutoff) enemies.removeAt(0) else break
        }
    }

    /** Returns the road surface height at a world X coordinate, or null over a gap. */
    fun surfaceAt(worldX: Float): Float? {
        for (p in pieces) {
            if (worldX in p.startX..p.endX) {
                return if (p.kind == SurfaceKind.GAP) null else p.heightAt(worldX)
            }
        }
        return GameConfig.GROUND_Y
    }

    /** True when the X coordinate lies on a ramp entry (used to trigger the launch). */
    fun rampAt(worldX: Float): Boolean {
        for (p in pieces) {
            if (p.kind == SurfaceKind.RAMP && worldX in p.startX..p.startX + 26f) return true
        }
        return false
    }

    private fun addFlat(length: Float, y: Float = GameConfig.GROUND_Y) {
        pieces.add(TrackPiece(cursor, length, y, y, SurfaceKind.FLAT))
        cursor += length
    }

    private fun addGap(length: Float) {
        pieces.add(TrackPiece(cursor, length, GameConfig.GROUND_Y, GameConfig.GROUND_Y, SurfaceKind.GAP))
        cursor += length
    }

    private fun addRamp(length: Float) {
        pieces.add(TrackPiece(cursor, length, GameConfig.GROUND_Y, GameConfig.GROUND_Y - 96f, SurfaceKind.RAMP))
        cursor += length
    }

    private fun addRingLine(startX: Float, count: Int, spacing: Float, y: Float) {
        repeat(count) { i ->
            rings.add(Ring(startX + i * spacing, y, bobPhase = i * 0.45f))
        }
    }

    private fun addRingArc(startX: Float, count: Int, spacing: Float, baseY: Float, height: Float) {
        repeat(count) { i ->
            val t = i / (count - 1).coerceAtLeast(1).toFloat()
            rings.add(Ring(startX + i * spacing, baseY - height * sin(t * PI.toFloat()), bobPhase = i * 0.4f))
        }
    }

    private fun maybeEnemy(x: Float, difficulty: Float, allowGround: Boolean = true) {
        if (rng.nextFloat() > 0.45f + difficulty * 0.35f) return
        val roll = rng.nextFloat()
        when {
            !allowGround || roll < 0.42f -> {
                val alt = GameConfig.GROUND_Y - 105f - rng.nextFloat() * (100f + difficulty * 95f)
                enemies.add(Enemy(x, alt, EnemyKind.DRONE, phase = rng.nextFloat() * 6.28f))
            }
            roll < 0.82f -> enemies.add(Enemy(x, GameConfig.GROUND_Y - 28f, EnemyKind.ROBOT))
            else -> enemies.add(Enemy(x, GameConfig.GROUND_Y - 36f, EnemyKind.HEAVY))
        }
    }

    private fun flatSection(difficulty: Float) {
        val length = 520f + rng.nextFloat() * 340f
        val start = cursor
        addFlat(length)
        addRingLine(start + 110f, 4 + rng.nextInt(3), 62f, GameConfig.GROUND_Y - 62f)
        val enemyX = start + length * (0.45f + rng.nextFloat() * 0.35f)
        maybeEnemy(enemyX, difficulty)
        if (difficulty > 0.25f && rng.nextFloat() < 0.35f) {
            maybeEnemy(enemyX + 130f, difficulty, allowGround = false)
        }
    }

    private fun rampSection(difficulty: Float) {
        val start = cursor
        addRamp(175f)
        val gapLen = 165f + rng.nextFloat() * (70f + difficulty * 75f)
        addGap(gapLen)
        addFlat(560f)
        addRingArc(start + 100f, 8, 52f, GameConfig.GROUND_Y - 58f, 145f)
        maybeEnemy(start + 175f + gapLen + 210f, difficulty)
    }

    private fun gapSection(difficulty: Float) {
        val start = cursor
        addFlat(260f + rng.nextFloat() * 140f)
        addRingLine(start + 80f, 3, 62f, GameConfig.GROUND_Y - 62f)
        val gapLen = 150f + rng.nextFloat() * (60f + difficulty * 85f)
        addGap(gapLen)
        addFlat(420f + rng.nextFloat() * 180f)
        addRingArc(start + 230f, 6, 50f, GameConfig.GROUND_Y - 52f, 120f)
        maybeEnemy(cursor - 180f, difficulty, allowGround = false)
    }

    private fun spikeSection(difficulty: Float) {
        val start = cursor
        addFlat(240f)
        val count = 2 + rng.nextInt(2 + (difficulty * 2).toInt())
        val spikeW = 34f
        val spikeStart = start + 190f
        for (i in 0 until count) {
            spikes.add(Spike(spikeStart + i * (spikeW + 6f), GameConfig.GROUND_Y, spikeW))
        }
        addRingArc(spikeStart - 20f, count * 2 + 2, 38f, GameConfig.GROUND_Y - 52f, 155f)
        addFlat(440f)
        maybeEnemy(cursor - 160f, difficulty)
    }

    private fun loopSection(difficulty: Float) {
        val start = cursor
        val radius = 118f + rng.nextFloat() * 18f
        val loopLen = radius * 2f + 220f
        addFlat(loopLen)
        val loop = TrackLoop(start + loopLen * 0.5f, GameConfig.GROUND_Y, radius)
        loops.add(loop)
        // Golden rings around the inside of the loop
        val ringCount = 12
        val pathRadius = radius - GameConfig.PLAYER_RADIUS
        repeat(ringCount) { i ->
            val angle = PI.toFloat() / 2f - (i / ringCount.toFloat()) * (2f * PI.toFloat())
            rings.add(
                Ring(
                    loop.centerX + (cos(angle) * pathRadius).toFloat(),
                    loop.centerY + (sin(angle) * pathRadius).toFloat(),
                    bobPhase = i * 0.3f
                )
            )
        }
        addRingLine(start + loopLen - 110f, 3, 48f, GameConfig.GROUND_Y - 60f)
        if (difficulty > 0.15f) maybeEnemy(start + loopLen - 60f, difficulty, allowGround = false)
    }
}
