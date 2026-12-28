package com.shadowrunner.game

import android.content.Context
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Game simulation: physics, spawning, combat, scoring and persistence. */
class GameEngine(context: Context, private val sfx: Sfx) {
    private val prefs = context.getSharedPreferences("shadow_runner_prefs", Context.MODE_PRIVATE)

    var viewW: Float = 1280f
    var viewH: Float = GameConfig.VIRTUAL_HEIGHT
    val basePlayerX: Float get() = viewW * 0.22f

    val world = WorldGenerator()
    val player = Player()
    val bullets = ArrayList<Bullet>()
    val shells = ArrayList<Shell>()
    val particles = ArrayList<Particle>()
    val floats = ArrayList<FloatingText>()

    var cameraX: Float = 0f
    var traveled: Float = 0f
    var speed: Float = GameConfig.START_SPEED
    var elapsed: Float = 0f
    var score: Float = 0f
    var bestScore: Float = 0f
    var ringsCollected: Int = 0
    var bestRings: Int = 0
    var chaos: Float = 0f
    var boostTimer: Float = 0f
    var gameOver: Boolean = false
    var gameOverTimer: Float = 0f
    var newRecord: Boolean = false
    var deathReason: String = ""

    private var coyoteTimer: Float = 0f
    private var burstLeft: Int = 0
    private var burstTimer: Float = 0f
    private var fireCooldown: Float = 0f
    private var rightHeld: Boolean = false
    private var trailTimer: Float = 0f

    init {
        bestScore = prefs.getFloat("best_score", 0f)
        bestRings = prefs.getInt("best_rings", 0)
        reset()
    }

    fun resize(width: Float, height: Float) {
        viewH = GameConfig.VIRTUAL_HEIGHT
        viewW = (width / height.coerceAtLeast(1f)) * viewH
        if (!gameOver) player.x = basePlayerX
    }

    fun reset() {
        world.reset()
        player.reset(basePlayerX, GameConfig.GROUND_Y - GameConfig.PLAYER_RADIUS)
        bullets.clear()
        shells.clear()
        particles.clear()
        floats.clear()
        cameraX = 0f
        traveled = 0f
        speed = GameConfig.START_SPEED
        elapsed = 0f
        score = 0f
        ringsCollected = 0
        chaos = 0f
        boostTimer = 0f
        gameOver = false
        gameOverTimer = 0f
        newRecord = false
        deathReason = ""
        coyoteTimer = 0f
        burstLeft = 0
        burstTimer = 0f
        fireCooldown = 0f
        rightHeld = false
        trailTimer = 0f
        world.generateUntil(viewW + 1600f)
    }

    val boostActive: Boolean get() = boostTimer > 0f
    val distanceMeters: Int get() = (traveled / 45f).toInt()
    val speedKmh: Int get() = (speed * 0.24f).toInt()

    fun onLeftTap() {
        if (gameOver) return
        val p = player
        if (p.loop != null) return
        if (p.onGround || coyoteTimer > 0f) {
            p.vy = GameConfig.JUMP_VELOCITY
            p.onGround = false
            p.jumpsUsed = 1
            p.spinning = false
            coyoteTimer = 0f
            burstDust(p.x, p.y + GameConfig.PLAYER_RADIUS, 10, GameConfig.COLOR_CYAN)
            sfx.play(Sfx.Type.JUMP)
        } else if (p.jumpsUsed < 2) {
            p.vy = GameConfig.DOUBLE_JUMP_VELOCITY
            p.jumpsUsed = 2
            p.spinning = true
            p.spinTimer = 0.68f
            burstDust(p.x, p.y, 16, GameConfig.COLOR_RED)
            floats.add(FloatingText(p.x, p.y - 48f, "SPIN!", GameConfig.COLOR_RED))
            sfx.play(Sfx.Type.SPIN)
        }
    }

    fun onRightDown() {
        rightHeld = true
        if (gameOver) return
        if (fireCooldown <= 0f && burstLeft == 0) startBurst()
    }

    fun onRightUp() {
        rightHeld = false
    }

    fun restartButtonRect(): RectF = RectF(
        viewW * 0.5f - 150f, viewH * 0.62f,
        viewW * 0.5f + 150f, viewH * 0.62f + 74f
    )

    fun onRestartTap(x: Float, y: Float): Boolean {
        if (!gameOver || gameOverTimer < 0.45f) return false
        val r = restartButtonRect()
        // Tapping the button or anywhere on the Game Over screen restarts.
        if (x in r.left - 40f..r.right + 40f && y in r.top - 40f..r.bottom + 40f) {
            reset()
            return true
        }
        if (y > viewH * 0.25f) {
            reset()
            return true
        }
        return false
    }

    fun update(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, GameConfig.MAX_DT)
        updateEffects(dt)
        if (gameOver) {
            gameOverTimer += dt
            return
        }

        elapsed += dt
        val baseSpeed = minOf(
            GameConfig.MAX_SPEED,
            GameConfig.START_SPEED + elapsed * GameConfig.SPEED_RAMP_PER_SEC
        )
        speed = baseSpeed + if (boostActive) 230f else 0f
        traveled += speed * dt

        if (boostActive) {
            boostTimer = (boostTimer - dt).coerceAtLeast(0f)
            chaos = 100f * (boostTimer / GameConfig.BOOST_DURATION)
            trailTimer -= dt
            if (trailTimer <= 0f) {
                trailTimer = 0.03f
                particles.add(
                    Particle(
                        player.x - 18f + Random.nextFloat() * 12f,
                        player.y + Random.nextFloat() * 36f - 18f,
                        -speed * 0.35f,
                        (Random.nextFloat() - 0.5f) * 90f,
                        5f + Random.nextFloat() * 8f,
                        if (Random.nextBoolean()) GameConfig.COLOR_RED else GameConfig.COLOR_GOLD,
                        0.35f, 0.35f
                    )
                )
            }
        }

        val inLoop = player.loop != null
        if (!inLoop) cameraX += speed * dt
        world.generateUntil(cameraX + viewW + 1400f)
        world.prune(cameraX)

        if (player.spinTimer > 0f) {
            player.spinTimer -= dt
            player.spinAngle += dt * 23f
            if (player.spinTimer <= 0f) player.spinning = false
        }
        if (player.shootFlash > 0f) player.shootFlash -= dt
        if (player.hurtFlash > 0f) player.hurtFlash -= dt

        updateLoop(dt)
        if (!inLoop && player.loop == null && !gameOver) updateGroundPhysics(dt)
        if (!gameOver) {
            updateWeapons(dt)
            updateRings()
            updateSpikes()
            updateEnemies(dt)
            score += speed * dt * 0.055f * if (boostActive) GameConfig.BOOST_SCORE_MULTIPLIER else 1
        }
    }

    private fun updateLoop(dt: Float) {
        val loop = player.loop ?: return
        val r = loop.radius - GameConfig.PLAYER_RADIUS
        loop.arcTravel += speed * dt
        val angle = PI.toFloat() / 2f - loop.arcTravel / r
        player.x = loop.centerX - cameraX + (cos(angle) * r)
        player.y = loop.centerY + (sin(angle) * r)
        player.spinning = true
        player.spinAngle += dt * 14f
        player.onGround = false
        player.vy = 0f
        if (loop.arcTravel >= loop.circumference) {
            loop.state = LoopState.DONE
            player.loop = null
            player.x = loop.centerX - cameraX
            player.y = GameConfig.GROUND_Y - GameConfig.PLAYER_RADIUS
            player.onGround = true
            player.jumpsUsed = 0
            player.spinning = false
            addChaos(18f)
            addScore(250f, "LOOP +250", GameConfig.COLOR_CYAN)
            burstDust(player.x, player.y, 24, GameConfig.COLOR_CYAN)
            sfx.play(Sfx.Type.LOOP)
        }
    }

    private fun updateGroundPhysics(dt: Float) {
        val p = player
        p.x += (basePlayerX - p.x) * minOf(1f, dt * 6f)
        p.vy = minOf(GameConfig.MAX_FALL_VELOCITY, p.vy + GameConfig.GRAVITY * dt)
        p.y += p.vy * dt

        val worldX = cameraX + p.x
        val ground = world.surfaceAt(worldX)
        if (ground != null && p.vy >= 0f && p.y + GameConfig.PLAYER_RADIUS >= ground) {
            p.y = ground - GameConfig.PLAYER_RADIUS
            p.vy = 0f
            p.onGround = true
            p.jumpsUsed = 0
            p.spinning = false
            coyoteTimer = 0.08f
        } else {
            p.onGround = false
            coyoteTimer = (coyoteTimer - dt).coerceAtLeast(0f)
        }

        if (p.onGround) {
            p.runPhase += dt * (speed / 90f)
            if (world.rampAt(worldX)) {
                p.vy = GameConfig.RAMP_LAUNCH_VELOCITY
                p.onGround = false
                p.spinning = true
                p.spinTimer = 0.6f
                coyoteTimer = 0f
                burstDust(p.x, p.y + GameConfig.PLAYER_RADIUS, 18, GameConfig.COLOR_RED)
                floats.add(FloatingText(p.x, p.y - 55f, "RAMP!", GameConfig.COLOR_GOLD))
                sfx.play(Sfx.Type.SPIN)
            } else {
                for (loop in world.loops) {
                    if (loop.state == LoopState.IDLE &&
                        abs((loop.centerX - cameraX) - p.x) < 30f
                    ) {
                        loop.state = LoopState.ACTIVE
                        loop.arcTravel = 0f
                        p.loop = loop
                        p.onGround = false
                        p.spinning = true
                        p.jumpsUsed = 1
                        sfx.play(Sfx.Type.LOOP)
                        break
                    }
                }
            }
        }

        if (p.y > GameConfig.VIRTUAL_HEIGHT + 140f) {
            triggerGameOver("ПРОВАЛ В ПУСТОТУ")
        }
    }

    private fun startBurst() {
        burstLeft = GameConfig.SHOT_BURST
        burstTimer = 0f
        fireCooldown = GameConfig.FIRE_COOLDOWN
    }

    private fun updateWeapons(dt: Float) {
        fireCooldown = (fireCooldown - dt).coerceAtLeast(0f)
        if (rightHeld && fireCooldown <= 0f && burstLeft == 0 && player.loop == null) {
            startBurst()
        }
        if (burstLeft > 0) {
            burstTimer -= dt
            if (burstTimer <= 0f) {
                fireBullet()
                burstLeft--
                burstTimer = GameConfig.BURST_INTERVAL
            }
        }

        for (i in bullets.size - 1 downTo 0) {
            val b = bullets[i]
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.life -= dt
            if (b.x > viewW + 60f || b.life <= 0f) bullets.removeAt(i)
        }
    }

    private fun fireBullet() {
        val muzzleX = player.x + 36f
        val muzzleY = player.y - 4f
        bullets.add(
            Bullet(
                muzzleX, muzzleY,
                GameConfig.BULLET_SPEED + speed * 0.35f,
                (Random.nextFloat() - 0.5f) * 70f
            )
        )
        shells.add(
            Shell(
                player.x + 12f, player.y - 10f,
                -110f - Random.nextFloat() * 130f,
                -210f - Random.nextFloat() * 130f,
                Random.nextFloat() * 6.28f,
                (Random.nextFloat() - 0.5f) * 26f
            )
        )
        player.shootFlash = 0.075f
        for (i in 0 until 5) {
            particles.add(
                Particle(
                    muzzleX, muzzleY,
                    220f + Random.nextFloat() * 260f,
                    (Random.nextFloat() - 0.5f) * 190f,
                    2.5f + Random.nextFloat() * 3f,
                    if (i % 2 == 0) GameConfig.COLOR_GOLD else GameConfig.COLOR_CYAN,
                    0.12f + Random.nextFloat() * 0.08f,
                    0.2f,
                    streak = true
                )
            )
        }
        sfx.play(Sfx.Type.SHOT)
    }

    private fun updateRings() {
        for (ring in world.rings) {
            if (ring.collected) continue
            val sx = ring.x - cameraX
            if (abs(sx - player.x) > 40f) continue
            val ry = ring.y + sin(elapsed * 4f + ring.bobPhase) * 4f
            if (abs(ry - (player.y - 6f)) < 42f) {
                ring.collected = true
                ringsCollected++
                addChaos(7f)
                addScore(30f, "+30", GameConfig.COLOR_GOLD)
                burstDust(sx, ry, 9, GameConfig.COLOR_GOLD)
                sfx.play(Sfx.Type.RING)
            }
        }
    }

    private fun updateSpikes() {
        for (spike in world.spikes) {
            if (spike.broken) continue
            val sx = spike.x - cameraX
            if (sx + spike.width < player.x - 24f || sx > player.x + 24f) continue
            val top = spike.y - 38f
            val bottom = spike.y
            if (player.y + GameConfig.PLAYER_RADIUS > top && player.y - GameConfig.PLAYER_RADIUS < bottom) {
                if (player.spinning || boostActive) {
                    spike.broken = true
                    addScore(60f, "SHATTER +60", GameConfig.COLOR_RED)
                    burstDust(sx + spike.width / 2f, top + 12f, 14, GameConfig.COLOR_RED)
                    sfx.play(Sfx.Type.EXPLODE)
                } else {
                    triggerGameOver("НАКОЛОТСЯ НА ШИПЫ")
                    return
                }
            }
        }
    }

    private fun updateEnemies(dt: Float) {
        for (e in world.enemies) {
            if (e.dead) continue
            e.phase += dt * 3.4f
            e.y = e.baseY + if (e.kind == EnemyKind.DRONE) sin(e.phase) * 28f else 0f
            if (e.hitFlash > 0f) e.hitFlash -= dt

            val sx = e.x - cameraX
            val halfW = if (e.kind == EnemyKind.HEAVY) 32f else 25f
            val halfH = if (e.kind == EnemyKind.DRONE) 20f else 28f

            // Bullet hits
            for (i in bullets.size - 1 downTo 0) {
                val b = bullets[i]
                if (b.x in sx - halfW - 8f..sx + halfW + 8f && b.y in e.y - halfH - 8f..e.y + halfH + 8f) {
                    bullets.removeAt(i)
                    e.hp--
                    e.hitFlash = 0.12f
                    burstDust(b.x, b.y, 7, GameConfig.COLOR_CYAN)
                    if (e.hp <= 0) killEnemy(e, sx)
                    else sfx.play(Sfx.Type.SHOT)
                    break
                }
            }
            if (e.dead) continue

            // Player contact
            if (abs(sx - player.x) < halfW + GameConfig.PLAYER_RADIUS - 8f &&
                abs(e.y - player.y) < halfH + GameConfig.PLAYER_RADIUS - 8f
            ) {
                if (player.spinning || boostActive) {
                    killEnemy(e, sx)
                } else {
                    triggerGameOver(if (e.kind == EnemyKind.DRONE) "СБИТ ДРОНОМ" else "УНИЧТОЖЕН РОБОТОМ")
                    return
                }
            }
        }
    }

    private fun killEnemy(e: Enemy, sx: Float) {
        e.dead = true
        val points = when (e.kind) {
            EnemyKind.HEAVY -> 200f
            EnemyKind.DRONE -> 140f
            EnemyKind.ROBOT -> 120f
        }
        addChaos(9f)
        addScore(points, "+${points.toInt()}", GameConfig.COLOR_CYAN)
        burstDust(sx, e.y, 22, GameConfig.COLOR_RED)
        burstDust(sx, e.y, 10, GameConfig.COLOR_GOLD)
        sfx.play(Sfx.Type.EXPLODE)
    }

    private fun addChaos(amount: Float) {
        if (boostActive) return
        chaos = (chaos + amount).coerceAtMost(100f)
        if (chaos >= 100f) {
            boostTimer = GameConfig.BOOST_DURATION
            floats.add(FloatingText(player.x, player.y - 80f, "CHAOS BOOST!", GameConfig.COLOR_RED))
            burstDust(player.x, player.y, 30, GameConfig.COLOR_RED)
            sfx.play(Sfx.Type.BOOST)
        }
    }

    private fun addScore(points: Float, label: String, color: Int) {
        val mult = if (boostActive) GameConfig.BOOST_SCORE_MULTIPLIER else 1
        val gain = points * mult
        score += gain
        floats.add(FloatingText(player.x + 10f, player.y - 52f, label, color))
    }

    private fun triggerGameOver(reason: String) {
        gameOver = true
        gameOverTimer = 0f
        deathReason = reason
        rightHeld = false
        burstLeft = 0
        sfx.play(Sfx.Type.DEATH)
        burstDust(player.x, player.y, 34, GameConfig.COLOR_RED)
        val finalScore = score.toInt()
        newRecord = finalScore > bestScore.toInt()
        if (newRecord) bestScore = score
        if (ringsCollected > bestRings) bestRings = ringsCollected
        prefs.edit()
            .putFloat("best_score", bestScore)
            .putInt("best_rings", bestRings)
            .apply()
    }

    private fun burstDust(x: Float, y: Float, count: Int, color: Int) {
        if (particles.size > 260) return
        repeat(count) {
            val angle = Random.nextFloat() * 2f * PI.toFloat()
            val v = 90f + Random.nextFloat() * 360f
            particles.add(
                Particle(
                    x, y,
                    cos(angle) * v - speed * 0.12f,
                    sin(angle) * v - 80f,
                    2f + Random.nextFloat() * 5f,
                    color,
                    0.25f + Random.nextFloat() * 0.4f,
                    0.65f,
                    gravity = 620f,
                    streak = Random.nextFloat() < 0.35f
                )
            )
        }
    }

    private fun updateEffects(dt: Float) {
        for (i in particles.size - 1 downTo 0) {
            val p = particles[i]
            p.life -= dt
            if (p.life <= 0f) {
                particles.removeAt(i)
                continue
            }
            p.vy += p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
        }
        for (i in shells.size - 1 downTo 0) {
            val s = shells[i]
            s.life -= dt
            if (s.life <= 0f) {
                shells.removeAt(i)
                continue
            }
            s.vy += GameConfig.GRAVITY * 0.65f * dt
            s.x += (s.vx - speed * 0.65f) * dt
            s.y += s.vy * dt
            s.rotation += s.spin * dt
            if (s.y > GameConfig.GROUND_Y - 4f) {
                s.y = GameConfig.GROUND_Y - 4f
                s.vy = -abs(s.vy) * 0.42f
                s.vx *= 0.7f
                s.spin *= 0.7f
            }
        }
        for (i in floats.size - 1 downTo 0) {
            val f = floats[i]
            f.life -= dt
            f.y -= 62f * dt
            if (f.life <= 0f) floats.removeAt(i)
        }
    }
}
