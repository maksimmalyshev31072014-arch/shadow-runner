package com.shadowrunner.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.SystemClock
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class GameRenderer(private val context: Context) : GLSurfaceView.Renderer {

    interface Listener {
        fun onHudUpdate(score: Int, timeLeft: Float, shots: Int, hits: Int, ammo: Int, magSize: Int)
        fun onRoundOver(score: Int, shots: Int, hits: Int, best: Int)
    }

    @Volatile var listener: Listener? = null

    // Camera
    @Volatile var yaw = 0f
    @Volatile var pitch = 0f

    // Input flags
    @Volatile var fireHeld = false
    @Volatile var reloadRequested = false

    private val random = Random(SystemClock.uptimeMillis())

    // GL objects
    private var program = 0
    private var aPos = 0
    private var aNorm = 0
    private var aUv = 0
    private var uMvp = 0
    private var uModel = 0
    private var uLightDir = 0
    private var uColor = 0
    private var uUseTex = 0
    private var uTex = 0
    private var uUvScale = 0

    private lateinit var cube: Mesh
    private lateinit var sphere: Mesh
    private lateinit var quad: Mesh

    private var texWall = 0
    private var texFloor = 0
    private var texCeiling = 0
    private var texTarget = 0
    private var texWhite = 0
    private var texMuzzle = 0

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val tmp = FloatArray(16)

    private val eye = Vec3(0f, 1.6f, 2.5f)
    private val center = Vec3()
    private val up = Vec3(0f, 1f, 0f)
    private val lightDir = floatArrayOf(-0.4f, 1.0f, 0.3f)

    // Game state
    private val magSize = 30
    private var ammo = 30
    private var score = 0
    private var shots = 0
    private var hits = 0
    private var timeLeft = 60f
    private var roundOver = false
    private var bestScore = 0
    private var surfaceReady = false

    private var lastFrameNs = 0L
    private var hudAccum = 0f
    private var shotCooldown = 0f
    private val fireInterval = 0.12f
    private var reloadTimer = 0f
    private val reloadTime = 1.2f

    private var recoil = 0f
    private var recoilVel = 0f
    private var muzzleTimer = 0f

    // Target
    private var targetPos = Vec3(0f, 1.6f, -6f)
    private var targetRadius = 0.55f
    private var targetAlive = true
    private var targetBob = 0f

    // Particles
    private data class Particle(
        var pos: Vec3,
        var vel: Vec3,
        var life: Float,
        var maxLife: Float,
        var size: Float,
        var r: Float, var g: Float, var b: Float
    )
    private val particles = ArrayList<Particle>(256)

    // Shell casings
    private data class Shell(
        var pos: Vec3,
        var vel: Vec3,
        var rot: Float,
        var rotVel: Float,
        var life: Float
    )
    private val shells = ArrayList<Shell>(64)

    private val prefs by lazy { context.getSharedPreferences("aim_prefs", Context.MODE_PRIVATE) }

    fun resetRound() {
        score = 0
        shots = 0
        hits = 0
        ammo = magSize
        timeLeft = 60f
        roundOver = false
        shotCooldown = 0f
        reloadTimer = 0f
        recoil = 0f
        recoilVel = 0f
        muzzleTimer = 0f
        particles.clear()
        shells.clear()
        if (surfaceReady) {
            spawnTarget()
        }
        bestScore = prefs.getInt("best_score", 0)
        listener?.onHudUpdate(score, timeLeft, shots, hits, ammo, magSize)
    }

    private fun spawnTarget() {
        // Spawn in front of player in a reachable area
        val x = randRange(random, -4.2f, 4.2f)
        val y = randRange(random, 0.8f, 3.2f)
        val z = randRange(random, -12f, -4.5f)
        targetPos.set(x, y, z)
        targetRadius = randRange(random, 0.45f, 0.65f)
        targetAlive = true
        targetBob = random.nextFloat() * 10f
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.9f, 0.96f, 1f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        program = GLUtil.linkProgram(VERT, FRAG)
        aPos = GLES20.glGetAttribLocation(program, "aPos")
        aNorm = GLES20.glGetAttribLocation(program, "aNorm")
        aUv = GLES20.glGetAttribLocation(program, "aUv")
        uMvp = GLES20.glGetUniformLocation(program, "uMvp")
        uModel = GLES20.glGetUniformLocation(program, "uModel")
        uLightDir = GLES20.glGetUniformLocation(program, "uLightDir")
        uColor = GLES20.glGetUniformLocation(program, "uColor")
        uUseTex = GLES20.glGetUniformLocation(program, "uUseTex")
        uTex = GLES20.glGetUniformLocation(program, "uTex")
        uUvScale = GLES20.glGetUniformLocation(program, "uUvScale")

        cube = MeshFactory.cube()
        sphere = MeshFactory.sphere(18, 24)
        quad = MeshFactory.quad()

        texWall = GLUtil.loadTexture(makeWallTexture())
        texFloor = GLUtil.loadTexture(makeFloorTexture())
        texCeiling = GLUtil.loadTexture(makeCeilingTexture())
        texTarget = GLUtil.loadTexture(makeTargetTexture())
        texWhite = GLUtil.loadTexture(makeWhiteTexture())
        texMuzzle = GLUtil.loadTexture(makeMuzzleTexture())

        bestScore = prefs.getInt("best_score", 0)
        lastFrameNs = SystemClock.elapsedRealtimeNanos()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / max(1, height).toFloat()
        Mat.perspective(proj, 60f, aspect, 0.1f, 80f)

        surfaceReady = true
        if (!roundOver) {
            spawnTarget()
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = SystemClock.elapsedRealtimeNanos()
        val dt = ((now - lastFrameNs).coerceAtMost(50_000_000L)) / 1_000_000_000f
        lastFrameNs = now
        update(dt)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(program)

        // camera
        val cy = cos(Math.toRadians(yaw.toDouble())).toFloat()
        val sy = sin(Math.toRadians(yaw.toDouble())).toFloat()
        val cp = cos(Math.toRadians(pitch.toDouble())).toFloat()
        val sp = sin(Math.toRadians(pitch.toDouble())).toFloat()
        // forward direction: yaw 0 looks toward -Z
        val fx = sy * cp
        val fy = sp
        val fz = -cy * cp
        center.set(eye.x + fx, eye.y + fy, eye.z + fz)
        Mat.lookAt(view, eye, center, up)
        Mat.multiply(vp, proj, view)

        GLES20.glUniform3f(uLightDir, lightDir[0], lightDir[1], lightDir[2])

        drawRoom()
        drawTarget()
        drawParticles()
        drawGunAndEffects(fx, fy, fz)
    }

    private fun update(dt: Float) {
        if (roundOver) {
            // keep particles animating a bit
            updateParticles(dt)
            updateShells(dt)
            muzzleTimer = max(0f, muzzleTimer - dt)
            recoil = max(0f, recoil - dt * 5f)
            return
        }

        timeLeft -= dt
        if (timeLeft <= 0f) {
            timeLeft = 0f
            roundOver = true
            if (score > bestScore) {
                bestScore = score
                prefs.edit().putInt("best_score", bestScore).apply()
            }
            listener?.onRoundOver(score, shots, hits, bestScore)
        }

        targetBob += dt
        // gentle bob
        // (render uses bob offset)

        shotCooldown = max(0f, shotCooldown - dt)
        if (reloadTimer > 0f) {
            reloadTimer -= dt
            if (reloadTimer <= 0f) {
                reloadTimer = 0f
                ammo = magSize
            }
        }
        if (reloadRequested) {
            reloadRequested = false
            startReload()
        }

        if (fireHeld && shotCooldown <= 0f && reloadTimer <= 0f && !roundOver) {
            tryShoot()
        }

        muzzleTimer = max(0f, muzzleTimer - dt)
        // recoil decay
        recoilVel -= recoil * 40f * dt
        recoilVel *= (1f - min(1f, dt * 10f))
        recoil += recoilVel * dt
        if (recoil < 0f) { recoil = 0f; recoilVel = 0f }

        updateParticles(dt)
        updateShells(dt)

        hudAccum += dt
        if (hudAccum >= 0.1f) {
            hudAccum = 0f
            listener?.onHudUpdate(score, max(0f, timeLeft), shots, hits, ammo, magSize)
        }
    }

    fun requestReload() { reloadRequested = true }

    private fun startReload() {
        if (reloadTimer > 0f || ammo == magSize) return
        reloadTimer = reloadTime
    }

    private fun tryShoot() {
        if (ammo <= 0) {
            startReload()
            shotCooldown = 0.2f
            return
        }
        ammo--
        shots++
        shotCooldown = fireInterval
        muzzleTimer = 0.045f
        recoilVel += 2.4f
        recoil = min(recoil + 0.06f, 0.18f)
        playShotSound()
        spawnShell()

        // hitscan: ray from camera center
        val cy = cos(Math.toRadians(yaw.toDouble())).toFloat()
        val sy = sin(Math.toRadians(yaw.toDouble())).toFloat()
        val cp = cos(Math.toRadians(pitch.toDouble())).toFloat()
        val sp = sin(Math.toRadians(pitch.toDouble())).toFloat()
        val dir = Vec3(sy * cp, sp, -cy * cp).normalize()
        if (targetAlive && rayHitsSphere(eye, dir, targetRenderPos(), targetRadius)) {
            hits++
            score += 10
            explodeTarget()
            spawnTarget()
        }
        listener?.onHudUpdate(score, max(0f, timeLeft), shots, hits, ammo, magSize)
    }

    private fun targetRenderPos(): Vec3 {
        return Vec3(targetPos.x, targetPos.y + sin(targetBob) * 0.12f, targetPos.z)
    }

    private fun rayHitsSphere(origin: Vec3, dir: Vec3, center: Vec3, radius: Float): Boolean {
        val ocx = origin.x - center.x
        val ocy = origin.y - center.y
        val ocz = origin.z - center.z
        val b = ocx * dir.x + ocy * dir.y + ocz * dir.z
        val c = ocx * ocx + ocy * ocy + ocz * ocz - radius * radius
        val h = b * b - c
        if (h < 0f) return false
        val t = -b - sqrt(h)
        return t > 0f
    }

    private fun explodeTarget() {
        val p = targetRenderPos()
        val count = 28
        for (i in 0 until count) {
            val v = Vec3(randRange(random, -1f, 1f), randRange(random, -0.2f, 1f), randRange(random, -1f, 1f))
            v.normalize().mul(randRange(random, 1.5f, 5.5f))
            val col = if (i % 3 == 0) floatArrayOf(1f, 0.85f, 0.2f) else floatArrayOf(1f, 0.45f, 0.45f)
            particles.add(
                Particle(
                    pos = Vec3(p.x + randRange(random, -0.2f, 0.2f), p.y + randRange(random, -0.2f, 0.2f), p.z + randRange(random, -0.2f, 0.2f)),
                    vel = v,
                    life = randRange(random, 0.4f, 0.9f),
                    maxLife = 0.9f,
                    size = randRange(random, 0.04f, 0.11f),
                    r = col[0], g = col[1], b = col[2]
                )
            )
        }
        playPopSound()
    }

    private fun spawnShell() {
        // spawn near gun ejection port in world-ish coordinates (approx based on camera)
        val cy = cos(Math.toRadians(yaw.toDouble())).toFloat()
        val sy = sin(Math.toRadians(yaw.toDouble())).toFloat()
        val cp = cos(Math.toRadians(pitch.toDouble())).toFloat()
        val sp = sin(Math.toRadians(pitch.toDouble())).toFloat()
        val forward = Vec3(sy * cp, sp, -cy * cp)
        val right = Vec3(cy, 0f, sy)
        val upv = Vec3(0f, 1f, 0f)
        val start = eye.copy().addScaled(forward, 0.8f).addScaled(right, 0.28f).addScaled(upv, -0.25f)
        val vel = right.copy().mul(randRange(random, 1.2f, 2.2f)).addScaled(upv, randRange(random, 1.2f, 2.2f)).addScaled(forward, randRange(random, -0.5f, 0.5f))
        shells.add(Shell(start, vel, random.nextFloat() * 360f, randRange(random, -540f, 540f), randRange(random, 0.6f, 1.0f)))
    }

    private fun updateParticles(dt: Float) {
        var i = 0
        while (i < particles.size) {
            val p = particles[i]
            p.life -= dt
            if (p.life <= 0f) {
                particles.removeAt(i)
                continue
            }
            p.vel.y -= 5.5f * dt
            p.pos.addScaled(p.vel, dt)
            if (p.pos.y < 0.05f) { p.pos.y = 0.05f; p.vel.y *= -0.25f; p.vel.x *= 0.7f; p.vel.z *= 0.7f }
            i++
        }
    }

    private fun updateShells(dt: Float) {
        var i = 0
        while (i < shells.size) {
            val s = shells[i]
            s.life -= dt
            if (s.life <= 0f) { shells.removeAt(i); continue }
            s.vel.y -= 9.8f * dt
            s.pos.addScaled(s.vel, dt)
            s.rot += s.rotVel * dt
            if (s.pos.y < 0.05f) { s.pos.y = 0.05f; s.vel.y *= -0.2f; s.vel.x *= 0.6f; s.vel.z *= 0.6f; s.rotVel *= 0.4f }
            i++
        }
    }
    // ---------------- Drawing ----------------

    private fun drawRoom() {
        // Floor (big quad made of scaled cube)
        drawCube(0f, -0.05f, -6f, 14f, 0.1f, 20f, 1f, 1f, 1f, texFloor, 12f)
        // Ceiling
        drawCube(0f, 4.2f, -6f, 14f, 0.1f, 20f, 0.96f, 0.97f, 1f, texCeiling, 6f)
        // Back wall
        drawCube(0f, 2.1f, -16f, 14f, 4.3f, 0.2f, 0.96f, 0.96f, 0.96f, texWall, 6f)
        // Front wall behind player (to enclose)
        drawCube(0f, 2.1f, 4f, 14f, 4.3f, 0.2f, 0.96f, 0.96f, 0.96f, texWall, 6f)
        // Left wall
        drawCube(-7f, 2.1f, -6f, 0.2f, 4.3f, 20f, 0.93f, 0.95f, 0.97f, texWall, 6f)
        // Right wall
        drawCube(7f, 2.1f, -6f, 0.2f, 4.3f, 20f, 0.93f, 0.95f, 0.97f, texWall, 6f)

        // Some range props for depth
        drawCube(0f, 0.4f, -10f, 2.4f, 0.8f, 1.2f, 0.72f, 0.76f, 0.80f, texWhite, 1f) // table
        drawCube(-3.5f, 0.25f, -7f, 0.8f, 0.5f, 0.8f, 0.65f, 0.70f, 0.75f, texWhite, 1f)
        drawCube(3.8f, 0.25f, -8.5f, 0.8f, 0.5f, 0.8f, 0.65f, 0.70f, 0.75f, texWhite, 1f)

        // Light strips on ceiling
        drawCube(-2.5f, 4.05f, -7f, 1.4f, 0.05f, 0.4f, 1f, 1f, 1f, texWhite, 1f)
        drawCube(2.5f, 4.05f, -7f, 1.4f, 0.05f, 0.4f, 1f, 1f, 1f, texWhite, 1f)
        drawCube(0f, 4.05f, -11f, 1.4f, 0.05f, 0.4f, 1f, 1f, 1f, texWhite, 1f)
    }

    private fun drawTarget() {
        if (!targetAlive) return
        val p = targetRenderPos()
        // shadow blob
        drawCube(p.x, 0.02f, p.z, targetRadius * 0.9f, 0.02f, targetRadius * 0.9f, 0.1f, 0.1f, 0.1f, texWhite, 1f)
        // billboard-ish sphere (uses target texture). We rotate it to face player a bit.
        Mat.identity(model)
        Mat.translate(model, p.x, p.y, p.z)
        val faceYaw = yaw
        Mat.rotate(model, -faceYaw, 0f, 1f, 0f)
        Mat.rotate(model, 10f * sin(targetBob * 1.4f), 0f, 0f, 1f)
        Mat.scale(model, targetRadius, targetRadius, targetRadius)
        drawMesh(sphere, model, 1f, 1f, 1f, texTarget)
    }

    private fun drawParticles() {
        for (p in particles) {
            val a = clamp(p.life / p.maxLife, 0f, 1f)
            Mat.identity(model)
            Mat.translate(model, p.pos.x, p.pos.y, p.pos.z)
            // face camera roughly by yaw
            Mat.rotate(model, -yaw, 0f, 1f, 0f)
            Mat.rotate(model, -pitch, 1f, 0f, 0f)
            val s = p.size * (0.6f + 0.4f * a)
            Mat.scale(model, s, s, s)
            drawMesh(cube, model, p.r * a + 0.2f, p.g * a + 0.2f, p.b * a + 0.2f, texWhite)
        }
    }

    private fun drawGunAndEffects(fx: Float, fy: Float, fz: Float) {
        // Build a camera-local basis
        val forward = Vec3(fx, fy, fz).normalize()
        val worldUp = Vec3(0f, 1f, 0f)
        val right = Vec3(
            forward.y * worldUp.z - forward.z * worldUp.y,
            forward.z * worldUp.x - forward.x * worldUp.z,
            forward.x * worldUp.y - forward.y * worldUp.x
        ).normalize()
        val upv = Vec3(
            right.y * forward.z - right.z * forward.y,
            right.z * forward.x - right.x * forward.z,
            right.x * forward.y - right.y * forward.x
        ).normalize()

        // Gun anchor (lower right of view)
        val gunBase = eye.copy()
            .addScaled(forward, 0.72f - recoil * 0.35f)
            .addScaled(right, 0.34f)
            .addScaled(upv, -0.34f + recoil * 0.08f)

        // recoil tilt
        val recoilPitch = recoil * 28f
        val sway = sin(targetBob * 0.8f) * 0.003f

        fun drawGunPart(localX: Float, localY: Float, localZ: Float, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float) {
            val worldPos = gunBase.copy()
                .addScaled(right, localX)
                .addScaled(upv, localY + sway)
                .addScaled(forward, localZ)

            Mat.identity(model)
            Mat.translate(model, worldPos.x, worldPos.y, worldPos.z)
            // orient to camera
            Mat.rotate(model, -yaw, 0f, 1f, 0f)
            Mat.rotate(model, -pitch - recoilPitch, 1f, 0f, 0f)
            Mat.scale(model, sx, sy, sz)
            drawMesh(cube, model, r, g, b, texWhite)
        }

        // AK-47 stylized from boxes (all in local gun space)
        // Receiver
        drawGunPart(0f, 0.0f, 0.0f, 0.10f, 0.07f, 0.28f, 0.32f, 0.24f, 0.16f)
        // Dust cover
        drawGunPart(0f, 0.055f, -0.02f, 0.085f, 0.02f, 0.24f, 0.28f, 0.20f, 0.14f)
        // Barrel
        drawGunPart(0f, 0.03f, -0.48f, 0.025f, 0.025f, 0.24f, 0.25f, 0.25f, 0.27f)
        // Gas tube
        drawGunPart(0f, 0.055f, -0.32f, 0.035f, 0.02f, 0.18f, 0.35f, 0.25f, 0.16f)
        // Front sight post
        drawGunPart(0f, 0.09f, -0.62f, 0.02f, 0.05f, 0.02f, 0.2f, 0.2f, 0.2f)
        // Rear sight
        drawGunPart(0f, 0.085f, -0.12f, 0.03f, 0.02f, 0.08f, 0.2f, 0.2f, 0.2f)
        // Stock
        drawGunPart(0f, -0.01f, 0.33f, 0.09f, 0.09f, 0.16f, 0.45f, 0.28f, 0.14f)
        drawGunPart(0f, -0.07f, 0.44f, 0.08f, 0.05f, 0.08f, 0.40f, 0.24f, 0.12f)
        // Pistol grip
        drawGunPart(0f, -0.13f, 0.08f, 0.045f, 0.11f, 0.06f, 0.25f, 0.16f, 0.10f)
        // Magazine
        drawGunPart(0f, -0.19f, -0.04f, 0.055f, 0.18f, 0.10f, 0.20f, 0.20f, 0.22f)
        drawGunPart(0f, -0.31f, -0.01f, 0.05f, 0.05f, 0.08f, 0.18f, 0.18f, 0.20f)
        // Handguard
        drawGunPart(0f, -0.01f, -0.28f, 0.07f, 0.055f, 0.16f, 0.48f, 0.30f, 0.16f)
        // Muzzle brake
        drawGunPart(0f, 0.03f, -0.74f, 0.035f, 0.035f, 0.03f, 0.18f, 0.18f, 0.2f)

        // Muzzle flash
        if (muzzleTimer > 0f) {
            val alpha = muzzleTimer / 0.045f
            val flashPos = gunBase.copy().addScaled(right, 0f).addScaled(upv, 0.03f + sway).addScaled(forward, -0.86f)
            Mat.identity(model)
            Mat.translate(model, flashPos.x, flashPos.y, flashPos.z)
            Mat.rotate(model, -yaw, 0f, 1f, 0f)
            Mat.rotate(model, -pitch, 1f, 0f, 0f)
            val s = 0.12f + (1f - alpha) * 0.08f
            Mat.scale(model, s, s, s)
            drawMesh(quad, model, 1.0f, 0.85f * alpha + 0.15f, 0.35f, texMuzzle)
            // side flash
            Mat.identity(model)
            Mat.translate(model, flashPos.x, flashPos.y, flashPos.z)
            Mat.rotate(model, -yaw + 90f, 0f, 1f, 0f)
            Mat.rotate(model, -pitch, 1f, 0f, 0f)
            Mat.scale(model, s * 0.8f, s * 0.8f, s * 0.8f)
            drawMesh(quad, model, 1.0f, 0.8f, 0.3f, texMuzzle)
        }

        // Flying shells
        for (s in shells) {
            Mat.identity(model)
            Mat.translate(model, s.pos.x, s.pos.y, s.pos.z)
            Mat.rotate(model, s.rot, 1f, 1f, 0.3f)
            Mat.scale(model, 0.025f, 0.012f, 0.012f)
            drawMesh(cube, model, 0.95f, 0.78f, 0.35f, texWhite)
        }
    }

    private fun drawCube(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float,
                         r: Float, g: Float, b: Float, tex: Int, uvScale: Float) {
        Mat.identity(model)
        Mat.translate(model, x, y, z)
        Mat.scale(model, sx, sy, sz)
        drawMesh(cube, model, r, g, b, tex, uvScale)
    }

    private fun drawMesh(mesh: Mesh, modelMat: FloatArray, r: Float, g: Float, b: Float, tex: Int, uvScale: Float = 1f) {
        Mat.multiply(mvp, vp, modelMat)

        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMat, 0)
        GLES20.glUniform4f(uColor, r, g, b, 1f)
        GLES20.glUniform1i(uUseTex, 1)
        GLES20.glUniform1f(uUvScale, uvScale)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glUniform1i(uTex, 0)

        mesh.buffer.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, mesh.stride, mesh.buffer)

        mesh.buffer.position(3)
        GLES20.glEnableVertexAttribArray(aNorm)
        GLES20.glVertexAttribPointer(aNorm, 3, GLES20.GL_FLOAT, false, mesh.stride, mesh.buffer)

        mesh.buffer.position(6)
        GLES20.glEnableVertexAttribArray(aUv)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, mesh.stride, mesh.buffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)

        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aNorm)
        GLES20.glDisableVertexAttribArray(aUv)
    }
    // ---------------- Textures / sounds ----------------

    private fun makeWallTexture(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(235, 238, 242))
        val p = Paint().apply { color = Color.rgb(190, 198, 206); strokeWidth = 4f; style = Paint.Style.STROKE }
        val step = 32
        for (i in 0..size step step) {
            c.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), p)
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
        }
        val p2 = Paint().apply { color = Color.rgb(210, 216, 222); strokeWidth = 2f }
        for (i in 0..size step step) {
            c.drawLine(i + step / 2f, 0f, i + step / 2f, size.toFloat(), p2)
        }
        // subtle noise
        val n = Paint().apply { color = Color.argb(18, 0, 0, 0) }
        val rnd = Random(1234)
        for (i in 0 until 1200) {
            val x = rnd.nextInt(size).toFloat()
            val y = rnd.nextInt(size).toFloat()
            c.drawPoint(x, y, n)
        }
        return bmp
    }

    private fun makeFloorTexture(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(205, 210, 215))
        val p = Paint().apply { color = Color.rgb(170, 176, 182); strokeWidth = 3f }
        val step = 32
        for (i in 0..size step step) {
            c.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), p)
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
        }
        val p2 = Paint().apply { color = Color.argb(35, 255, 255, 255) }
        for (i in 0..size step (step * 2)) c.drawRect(i.toFloat(), 0f, i + 8f, size.toFloat(), p2)
        return bmp
    }

    private fun makeCeilingTexture(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(245, 246, 248))
        val p = Paint().apply { color = Color.rgb(220, 224, 228); strokeWidth = 2f; style = Paint.Style.STROKE }
        val step = 64
        for (i in 0..size step step) {
            c.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), p)
            c.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), p)
        }
        return bmp
    }

    private fun makeWhiteTexture(): Bitmap {
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        return bmp
    }

    private fun makeMuzzleTexture(): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size / 2f, size / 2f, size / 2f,
                intArrayOf(Color.argb(255, 255, 255, 220), Color.argb(255, 255, 200, 80), Color.argb(0, 255, 120, 0)),
                floatArrayOf(0f, 0.35f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        val spike = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(220, 255, 240, 180) }
        for (i in 0 until 10) {
            val a = i * 36f
            val rad = Math.toRadians(a.toDouble())
            val x1 = size / 2f + cos(rad).toFloat() * size * 0.12f
            val y1 = size / 2f + sin(rad).toFloat() * size * 0.12f
            val x2 = size / 2f + cos(rad).toFloat() * size * 0.48f
            val y2 = size / 2f + sin(rad).toFloat() * size * 0.48f
            spike.strokeWidth = 6f
            c.drawLine(x1, y1, x2, y2, spike)
        }
        return bmp
    }

    private fun makeTargetTexture(): Bitmap {
        val w = 512
        val h = 512
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.35f, h * 0.35f, w * 0.75f,
                intArrayOf(Color.rgb(255, 245, 120), Color.rgb(255, 214, 90), Color.rgb(245, 140, 60)),
                floatArrayOf(0f, 0.6f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Border/shading vignette
        val vignette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.5f, h * 0.45f, w * 0.62f,
                intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(70, 120, 40, 0)),
                floatArrayOf(0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vignette)

        // Face
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(130, 70, 20); style = Paint.Style.STROKE; strokeWidth = 10f }
        val eyeWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        val pupil = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 30, 30); style = Paint.Style.FILL }
        val brow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(90, 50, 15); strokeWidth = 14f; strokeCap = Paint.Cap.ROUND }

        // eyes
        c.drawCircle(w * 0.36f, h * 0.42f, 42f, eyeWhite)
        c.drawCircle(w * 0.64f, h * 0.42f, 42f, eyeWhite)
        c.drawCircle(w * 0.36f, h * 0.42f, 42f, outline)
        c.drawCircle(w * 0.64f, h * 0.42f, 42f, outline)
        c.drawCircle(w * 0.38f, h * 0.44f, 16f, pupil)
        c.drawCircle(w * 0.66f, h * 0.44f, 16f, pupil)
        // silly brows
        c.drawLine(w * 0.28f, h * 0.34f, w * 0.44f, h * 0.31f, brow)
        c.drawLine(w * 0.56f, h * 0.31f, w * 0.72f, h * 0.35f, brow)

        // cheeks
        val cheek = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 255, 90, 90) }
        c.drawCircle(w * 0.26f, h * 0.52f, 28f, cheek)
        c.drawCircle(w * 0.74f, h * 0.52f, 28f, cheek)

        // mouth
        val mouth = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(90, 40, 20); style = Paint.Style.STROKE; strokeWidth = 12f; strokeCap = Paint.Cap.ROUND }
        c.drawArc(w * 0.36f, h * 0.50f, w * 0.64f, h * 0.66f, 15f, 150f, false, mouth)
        // tooth
        val tooth = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        c.drawRect(w * 0.50f, h * 0.56f, w * 0.55f, h * 0.61f, tooth)

        // Name banner
        val banner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(220, 20, 24, 28) }
        c.drawRoundRect(w * 0.10f, h * 0.72f, w * 0.90f, h * 0.90f, 28f, 28f, banner)
        val bannerStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 210, 80); style = Paint.Style.STROKE; strokeWidth = 6f }
        c.drawRoundRect(w * 0.10f, h * 0.72f, w * 0.90f, h * 0.90f, 28f, 28f, bannerStroke)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 92f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        c.drawText("МАТВЕЙ", w * 0.5f, h * 0.84f, textPaint)

        // Little sparkles
        val spark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(160, 255, 255, 255); strokeWidth = 6f; strokeCap = Paint.Cap.ROUND }
        c.drawLine(70f, 90f, 110f, 90f, spark)
        c.drawLine(90f, 70f, 90f, 110f, spark)
        c.drawLine(420f, 120f, 450f, 120f, spark)
        c.drawLine(435f, 105f, 435f, 135f, spark)

        return bmp
    }

    private fun playShotSound() {
        try { Sfx.playShot(context) } catch (_: Throwable) {}
    }
    private fun playPopSound() {
        try { Sfx.playPop(context) } catch (_: Throwable) {}
    }

    companion object {
        private const val VERT = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPos;
            attribute vec3 aNorm;
            attribute vec2 aUv;
            varying vec3 vNorm;
            varying vec2 vUv;
            void main() {
                vNorm = mat3(uModel) * aNorm;
                vUv = aUv;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FRAG = """
            precision mediump float;
            varying vec3 vNorm;
            varying vec2 vUv;
            uniform vec3 uLightDir;
            uniform vec4 uColor;
            uniform sampler2D uTex;
            uniform float uUvScale;
            void main() {
                vec3 n = normalize(vNorm);
                vec3 l = normalize(uLightDir);
                float diff = max(dot(n, l), 0.0);
                float ambient = 0.45;
                float light = ambient + diff * 0.65;
                vec4 tex = texture2D(uTex, vUv * uUvScale);
                vec3 col = tex.rgb * uColor.rgb * light;
                gl_FragColor = vec4(col, tex.a * uColor.a);
            }
        """
    }
}
