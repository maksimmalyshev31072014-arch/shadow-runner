package com.shadowrunner.game

import android.graphics.Color

/**
 * Shared tuning constants and palette for Shadow Runner.
 * Everything is expressed in virtual units where virtual height = 720.
 */
object GameConfig {
    const val VIRTUAL_HEIGHT = 720f
    const val GROUND_Y = 545f
    const val GRAVITY = 2150f
    const val JUMP_VELOCITY = -790f
    const val DOUBLE_JUMP_VELOCITY = -720f
    const val RAMP_LAUNCH_VELOCITY = -980f
    const val MAX_FALL_VELOCITY = 1500f
    const val PLAYER_RADIUS = 26f
    const val MAX_DT = 0.034f
    const val START_SPEED = 520f
    const val MAX_SPEED = 1260f
    const val SPEED_RAMP_PER_SEC = 9.5f
    const val BULLET_SPEED = 1750f
    const val SHOT_BURST = 3
    const val BURST_INTERVAL = 0.085f
    const val FIRE_COOLDOWN = 0.42f
    const val BOOST_DURATION = 6.5f
    const val BOOST_SCORE_MULTIPLIER = 2

    val COLOR_BG_TOP = 0xFF06050E.toInt()
    val COLOR_BG_BOTTOM = 0xFF1B0820.toInt()
    val COLOR_RED = 0xFFFF2A3C.toInt()
    val COLOR_RED_DARK = 0xFF7A0D22.toInt()
    val COLOR_CYAN = 0xFF28E7FF.toInt()
    val COLOR_GOLD = 0xFFFFD23F.toInt()
    val COLOR_ROAD = 0xFF100D1C.toInt()
    val COLOR_ROAD_EDGE = 0xFF3A2440.toInt()
    val COLOR_WHITE = Color.WHITE
    val COLOR_MUTED = 0xFF9A90A8.toInt()
}
