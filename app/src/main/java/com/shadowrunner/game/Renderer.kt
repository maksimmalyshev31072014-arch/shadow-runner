package com.shadowrunner.game

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** All Canvas drawing for Shadow Runner, in virtual coordinates (height = 720). */
class Renderer {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD }
    private val path = Path()

    private fun glowLine(
        c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float,
        color: Int, width: Float, glow: Float = width * 3.2f
    ) {
        stroke.color = color
        stroke.alpha = 55
        stroke.strokeWidth = glow
        c.drawLine(x0, y0, x1, y1, stroke)
        stroke.alpha = 255
        stroke.strokeWidth = width
        c.drawLine(x0, y0, x1, y1, stroke)
    }

    fun render(c: Canvas, g: GameEngine, now: Float) {
        val w = g.viewW
        val h = g.viewH
        drawBackground(c, g, now)
        drawSkyline(c, g)
        drawRoad(c, g)
        drawLoops(c, g, front = false)
        drawSpikes(c, g)
        drawRings(c, g, now)
        drawEnemies(c, g)
        drawShells(c, g)
        drawBullets(c, g)
        drawPlayer(c, g, now)
        drawLoops(c, g, front = true)
        drawParticles(c, g)
        drawFloatingText(c, g)
        drawHud(c, g, now)
        if (g.gameOver) drawGameOver(c, g, now)
    }

    private fun drawBackground(c: Canvas, g: GameEngine, now: Float) {
        fill.shader = LinearGradient(
            0f, 0f, 0f, g.viewH,
            GameConfig.COLOR_BG_TOP, GameConfig.COLOR_BG_BOTTOM, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, g.viewW, g.viewH, fill)
        fill.shader = null

        // Crimson moon with halo
        val mx = g.viewW * 0.78f
        val my = 165f
        fill.shader = RadialGradient(
            mx, my, 10f, mx, my, 235f,
            longArrayOf(0x66FF2A3CL, 0x22FF2A3CL, 0x00000000L),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(mx, my, 235f, fill)
        fill.shader = null
        fill.color = 0xFFB3122E.toInt()
        c.drawCircle(mx, my, 76f, fill)
        fill.color = 0xFF220A1B.toInt()
        c.drawCircle(mx - 18f, my - 14f, 22f, fill)
        c.drawCircle(mx + 24f, my + 18f, 14f, fill)

        // Parallax stars
        fill.color = 0xFFB9D6FF.toInt()
        for (i in 0 until 65) {
            val sx = ((i * 197.3f - g.cameraX * 0.04f) % (g.viewW + 60f) + g.viewW + 60f) % (g.viewW + 60f) - 30f
            val sy = (i * 83.7f) % 390f + 18f
            val twinkle = 0.55f + 0.45f * sin(now * 3f + i)
            fill.alpha = (200 * twinkle).toInt()
            c.drawCircle(sx, sy, if (i % 7 == 0) 2.1f else 1.2f, fill)
        }
        fill.alpha = 255

        // Neon horizon grid
        val horizon = 420f
        glowLine(c, 0f, horizon, g.viewW, horizon, GameConfig.COLOR_RED, 2f, 16f)
        stroke.color = 0x3328E7FF
        stroke.strokeWidth = 1f
        for (i in -8..24) {
            val x = i * 110f - (g.cameraX * 0.18f) % 110f
            c.drawLine(x, horizon, x + (x - g.viewW / 2f) * 0.45f, g.viewH, stroke)
        }
        for (i in 1..6) {
            val y = horizon + i * i * 7.5f
            if (y < g.viewH) c.drawLine(0f, y, g.viewW, y, stroke)
        }
    }

    private fun drawSkyline(c: Canvas, g: GameEngine) {
        drawBuildings(c, g, 0.12f, 418f, 0xFF0C0918.toInt(), 0xFF1A1232.toInt(), 95f, 175f, 1)
        drawBuildings(c, g, 0.26f, 448f, 0xFF120B22.toInt(), 0xFF29113A.toInt(), 72f, 145f, 2)
    }

    private fun drawBuildings(
        c: Canvas, g: GameEngine, parallax: Float, baseY: Float,
        bodyColor: Int, edgeColor: Int, minH: Float, maxH: Float, seed: Int
    ) {
        val bw = 92f
        val offset = g.cameraX * parallax
        val first = (offset / bw).toInt() - 1
        val count = (g.viewW / bw).toInt() + 3
        for (i in first until first + count) {
            val hash = ((i.toLong() * 2654435761L + seed * 97L) and 0x7FFFFFFFL).toInt()
            val bh = minH + (hash % 1000) / 1000f * (maxH - minH)
            val x = i * bw - offset
            val y = baseY - bh
            fill.color = bodyColor
            c.drawRect(x + 4f, y, x + bw - 6f, baseY, fill)
            stroke.color = edgeColor
            stroke.strokeWidth = 1.5f
            c.drawRect(x + 4f, y, x + bw - 6f, baseY, stroke)
            // Neon rooftop antenna or light strip
            if (hash % 3 == 0) {
                glowLine(c, x + 10f, y, x + bw - 12f, y, GameConfig.COLOR_CYAN, 1.6f, 8f)
            } else if (hash % 3 == 1) {
                glowLine(c, x + bw * 0.5f, y - 24f, x + bw * 0.5f, y, GameConfig.COLOR_RED, 1.6f, 8f)
            }
            // Windows
            val cols = 3
            val rows = (bh / 22f).toInt()
            for (r in 0 until rows) {
                for (col in 0 until cols) {
                    if (((hash + r * 13 + col * 31) % 7) < 3) {
                        fill.color = if ((r + col) % 4 == 0) 0x88FF2A3C.toInt() else 0x6628E7FF
                        c.drawRect(
                            x + 14f + col * 22f, y + 12f + r * 22f,
                            x + 24f + col * 22f, y + 20f + r * 22f, fill
                        )
                    }
                }
            }
        }
    }

    private fun drawRoad(c: Canvas, g: GameEngine) {
        val h = g.viewH
        for (p in g.world.pieces) {
            val x0 = p.startX - g.cameraX
            val x1 = p.endX - g.cameraX
            if (x1 < -80f || x0 > g.viewW + 80f) continue
            if (p.kind == SurfaceKind.GAP) {
                // Abyss with warning edges
                fill.color = 0xFF040208.toInt()
                c.drawRect(x0, GameConfig.GROUND_Y, x1, h, fill)
                glowLine(c, x0, GameConfig.GROUND_Y, x0, h, GameConfig.COLOR_RED, 3f, 16f)
                glowLine(c, x1, GameConfig.GROUND_Y, x1, h, GameConfig.COLOR_RED, 3f, 16f)
                glowLine(c, x0, GameConfig.GROUND_Y, x1, GameConfig.GROUND_Y, 0x44FF2A3C, 2f, 12f)
                // Hazard chevrons at gap rims
                for (k in 0..2) {
                    val yy = GameConfig.GROUND_Y + 24f + k * 34f
                    stroke.color = 0xAAFF2A3C.toInt()
                    stroke.strokeWidth = 4f
                    c.drawLine(x0 - 16f, yy, x0 + 6f, yy + 14f, stroke)
                    c.drawLine(x1 - 6f, yy + 14f, x1 + 16f, yy, stroke)
                }
                continue
            }

            val y0 = p.y
            val y1 = p.endY
            path.reset()
            path.moveTo(x0, y0)
            path.lineTo(x1, y1)
            path.lineTo(x1, h)
            path.lineTo(x0, h)
            path.close()
            fill.color = GameConfig.COLOR_ROAD
            c.drawPath(path, fill)

            // Subtle glowing under-rail
            fill.color = 0xFF1A0F2A.toInt()
            path.reset()
            path.moveTo(x0, y0 + 26f)
            path.lineTo(x1, y1 + 26f)
            path.lineTo(x1, y1 + 42f)
            path.lineTo(x0, y0 + 42f)
            path.close()
            c.drawPath(path, fill)

            // Top rail glow
            glowLine(c, x0, y0, x1, y1, GameConfig.COLOR_CYAN, 4f, 20f)
            glowLine(c, x0, y0 + 7f, x1, y1 + 7f, GameConfig.COLOR_RED, 1.5f, 7f)

            // Dashed speed lines on the road surface
            val dashStep = 108f
            val startDash = ((p.startX / dashStep).toInt()) * dashStep
            var dx = startDash
            while (dx < p.endX) {
                val a = dx.coerceIn(p.startX, p.endX) - g.cameraX
                val b = (dx + 46f).coerceIn(p.startX, p.endX) - g.cameraX
                if (b > a) {
                    val ay = p.heightAt(dx.coerceIn(p.startX, p.endX)) + 62f
                    val by = p.heightAt((dx + 46f).coerceIn(p.startX, p.endX)) + 62f
                    stroke.color = if (p.kind == SurfaceKind.RAMP) 0xCCFF2A3C.toInt() else 0x5528E7FF
                    stroke.strokeWidth = 4f
                    c.drawLine(a, ay, b, by, stroke)
                    stroke.color = 0x33FF2A3C
                    stroke.strokeWidth = 2f
                    c.drawLine(a, ay + 92f, b, by + 92f, stroke)
                }
                dx += dashStep
            }

            if (p.kind == SurfaceKind.RAMP) {
                // Launch chevrons on the ramp wedge
                for (k in 0..2) {
                    val t = 0.2f + k * 0.27f
                    val rx = x0 + (x1 - x0) * t
                    val ry = y0 + (y1 - y0) * t + 32f
                    stroke.color = GameConfig.COLOR_GOLD
                    stroke.strokeWidth = 4f
                    c.drawLine(rx - 14f, ry + 18f, rx, ry - 6f, stroke)
                    c.drawLine(rx, ry - 6f, rx + 14f, ry + 18f, stroke)
                }
            }
        }
    }

    private fun drawLoops(c: Canvas, g: GameEngine, front: Boolean) {
        for (loop in g.world.loops) {
            val sx = loop.centerX - g.cameraX
            if (sx + loop.radius < -80f || sx - loop.radius > g.viewW + 80f) continue
            val cy = loop.centerY
            val r = loop.radius
            val hot = loop.state == LoopState.ACTIVE || g.boostActive
            if (!front) {
                stroke.color = 0xFF1A1226.toInt()
                stroke.strokeWidth = 28f
                c.drawCircle(sx, cy, r, stroke)
                stroke.color = 0x5528E7FF
                stroke.strokeWidth = 18f
                c.drawCircle(sx, cy, r, stroke)
                glowLine(c, sx - r, cy, sx - r, cy + r, GameConfig.COLOR_CYAN, 2.5f, 12f)
                glowLine(c, sx + r, cy - r, sx + r, cy, GameConfig.COLOR_RED, 2.5f, 12f)
                // Vertical support pillars
                stroke.color = 0xFF2A1838.toInt()
                stroke.strokeWidth = 10f
                c.drawLine(sx - r, cy, sx - r, GameConfig.GROUND_Y, stroke)
                c.drawLine(sx + r, cy, sx + r, GameConfig.GROUND_Y, stroke)
            } else {
                val col = if (hot) GameConfig.COLOR_RED else GameConfig.COLOR_CYAN
                stroke.color = col
                stroke.alpha = 90
                stroke.strokeWidth = 12f
                c.drawArc(
                    RectF(sx - r, cy - r, sx + r, cy + r),
                    185f, 170f, false, stroke
                )
                stroke.alpha = 255
                stroke.strokeWidth = 3f
                c.drawArc(
                    RectF(sx - r, cy - r, sx + r, cy + r),
                    185f, 170f, false, stroke
                )
                // "LOOP" badge above the arch
                text.color = if (hot) GameConfig.COLOR_RED else GameConfig.COLOR_CYAN
                text.textAlign = Paint.Align.CENTER
                text.textSize = 17f
                c.drawText("LOOP", sx, cy - r - 22f, text)
            }
        }
    }

    private fun drawSpikes(c: Canvas, g: GameEngine) {
        for (s in g.world.spikes) {
            if (s.broken) continue
            val x = s.x - g.cameraX
            if (x + s.width < -30f || x > g.viewW + 30f) continue
            fill.color = 0xFF2A2535.toInt()
            c.drawRect(x - 2f, s.y - 5f, x + s.width + 2f, s.y + 3f, fill)
            val count = 3
            val step = s.width / count
            for (i in 0 until count) {
                val bx = x + i * step
                path.reset()
                path.moveTo(bx, s.y - 4f)
                path.lineTo(bx + step * 0.5f, s.y - 40f)
                path.lineTo(bx + step, s.y - 4f)
                path.close()
                fill.color = 0xFF5A6274.toInt()
                c.drawPath(path, fill)
                path.reset()
                path.moveTo(bx + step * 0.32f, s.y - 23f)
                path.lineTo(bx + step * 0.5f, s.y - 40f)
                path.lineTo(bx + step * 0.68f, s.y - 23f)
                path.close()
                fill.color = GameConfig.COLOR_RED
                c.drawPath(path, fill)
            }
            glowLine(c, x, s.y - 3f, x + s.width, s.y - 3f, GameConfig.COLOR_RED, 2f, 10f)
        }
    }

    private fun drawRings(c: Canvas, g: GameEngine, now: Float) {
        for (ring in g.world.rings) {
            if (ring.collected) continue
            val sx = ring.x - g.cameraX
            if (sx < -40f || sx > g.viewW + 40f) continue
            val sy = ring.y + sin(now * 4f + ring.bobPhase) * 4f
            stroke.color = 0x44FFD23F
            stroke.strokeWidth = 9f
            c.drawOval(sx - 12f, sy - 17f, sx + 12f, sy + 17f, stroke)
            stroke.color = GameConfig.COLOR_GOLD
            stroke.strokeWidth = 4.5f
            c.drawOval(sx - 12f, sy - 17f, sx + 12f, sy + 17f, stroke)
            stroke.color = 0xFFFFF3A8.toInt()
            stroke.strokeWidth = 2f
            c.drawArc(RectF(sx - 9f, sy - 14f, sx + 9f, sy + 14f), 205f, 95f, false, stroke)
        }
    }

    private fun drawEnemies(c: Canvas, g: GameEngine) {
        for (e in g.world.enemies) {
            if (e.dead) continue
            val x = e.x - g.cameraX
            if (x < -70f || x > g.viewW + 70f) continue
            val y = e.y
            val flash = e.hitFlash > 0f
            if (e.kind == EnemyKind.DRONE) {
                // Rotor discs
                stroke.color = 0x8828E7FF.toInt()
                stroke.strokeWidth = 3f
                val spin = (g.elapsed * 34f + e.phase)
                c.drawLine(x - 36f + cos(spin) * 10f, y - 22f, x - 10f, y - 22f, stroke)
                c.drawLine(x + 10f, y - 22f, x + 36f - cos(spin) * 10f, y - 22f, stroke)
                stroke.color = 0x553A3446.toInt()
                stroke.strokeWidth = 4f
                c.drawLine(x - 38f, y - 22f, x - 10f, y - 22f, stroke)
                c.drawLine(x + 10f, y - 22f, x + 38f, y - 22f, stroke)
                fill.color = if (flash) Color.WHITE else 0xFF24202E.toInt()
                c.drawOval(x - 24f, y - 17f, x + 24f, y + 15f, fill)
                stroke.color = GameConfig.COLOR_RED
                stroke.strokeWidth = 2f
                c.drawOval(x - 24f, y - 17f, x + 24f, y + 15f, stroke)
                fill.color = GameConfig.COLOR_RED
                c.drawCircle(x - 7f, y - 1f, 4.5f, fill)
                c.drawCircle(x + 7f, y - 1f, 4.5f, fill)
                fill.color = 0x44FF2A3C
                c.drawCircle(x, y + 18f, 9f, fill)
            } else {
                val big = e.kind == EnemyKind.HEAVY
                val hw = if (big) 31f else 24f
                val hh = if (big) 32f else 26f
                val step = sin(g.elapsed * 11f + e.phase) * 7f
                stroke.color = 0xFF4B4458.toInt()
                stroke.strokeWidth = 7f
                c.drawLine(x - 11f, y + hh - 8f, x - 11f + step, y + hh + 12f, stroke)
                c.drawLine(x + 11f, y + hh - 8f, x + 11f - step, y + hh + 12f, stroke)
                fill.color = if (flash) Color.WHITE else (if (big) 0xFF2B1A2A.toInt() else 0xFF262230.toInt())
                c.drawRoundRect(RectF(x - hw, y - hh, x + hw, y + hh), 8f, 8f, fill)
                stroke.color = GameConfig.COLOR_RED
                stroke.strokeWidth = 2.5f
                c.drawRoundRect(RectF(x - hw, y - hh, x + hw, y + hh), 8f, 8f, stroke)
                // Visor
                fill.color = GameConfig.COLOR_RED
                c.drawRect(x - hw + 7f, y - 11f, x + hw - 7f, y - 3f, fill)
                if (big) {
                    fill.color = GameConfig.COLOR_GOLD
                    c.drawRect(x - 10f, y + 8f, x + 10f, y + 15f, fill)
                    stroke.color = GameConfig.COLOR_RED
                    stroke.strokeWidth = 3f
                    c.drawLine(x, y - hh, x, y - hh - 16f, stroke)
                    fill.color = GameConfig.COLOR_RED
                    c.drawCircle(x, y - hh - 18f, 4f, fill)
                } else {
                    stroke.color = 0xFF6D6478.toInt()
                    stroke.strokeWidth = 3f
                    c.drawLine(x - hw + 3f, y - hh, x - hw - 5f, y - hh - 13f, stroke)
                }
                // Armour shoulder highlights
                fill.color = 0xFF4A4258.toInt()
                c.drawRect(x - hw - 5f, y - 5f, x - hw + 3f, y + 14f, fill)
                c.drawRect(x + hw - 3f, y - 5f, x + hw + 5f, y + 14f, fill)
            }
        }
    }

    private fun drawBullets(c: Canvas, g: GameEngine) {
        for (b in g.bullets) {
            glowLine(c, b.x - 32f, b.y, b.x + 6f, b.y, GameConfig.COLOR_CYAN, 3.5f, 14f)
            fill.color = Color.WHITE
            c.drawCircle(b.x + 4f, b.y, 3.2f, fill)
        }
    }

    private fun drawShells(c: Canvas, g: GameEngine) {
        for (s in g.shells) {
            c.save()
            c.translate(s.x, s.y)
            c.rotate(Math.toDegrees(s.rotation.toDouble()).toFloat())
            fill.color = GameConfig.COLOR_GOLD
            c.drawRect(-5f, -2f, 5f, 2f, fill)
            fill.color = 0xFFB8862A.toInt()
            c.drawRect(-5f, -2f, -2f, 2f, fill)
            c.restore()
        }
    }

    private fun drawPlayer(c: Canvas, g: GameEngine, now: Float) {
        val p = g.player
        c.save()
        c.translate(p.x, p.y)

        if (g.boostActive) {
            val pulse = 1f + 0.12f * sin(now * 18f)
            fill.shader = RadialGradient(
                0f, 0f, 12f, 0f, 0f, 68f * pulse,
                longArrayOf(0x88FF2A3CL, 0x33FF2A3CL, 0x00000000L),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
            c.drawCircle(0f, 0f, 68f * pulse, fill)
            fill.shader = null
        }

        if (p.spinning) {
            c.rotate(Math.toDegrees(p.spinAngle.toDouble()).toFloat())
            drawSpinBall(c, g)
        } else {
            drawRunner(c, g, now)
        }

        if (p.hurtFlash > 0f) {
            fill.color = 0x99FFFFFF.toInt()
            c.drawCircle(0f, 0f, 34f, fill)
        }
        c.restore()
    }

    private fun drawSpinBall(c: Canvas, g: GameEngine) {
        val r = 27f
        // Rotating black & red quill star
        path.reset()
        val spikes = 12
        for (i in 0 until spikes * 2) {
            val a = i * PI.toFloat() / spikes
            val rad = if (i % 2 == 0) r + 13f else r - 2f
            val x = cos(a) * rad
            val y = sin(a) * rad
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        fill.color = 0xFF14121B.toInt()
        c.drawPath(path, fill)
        stroke.color = GameConfig.COLOR_RED
        stroke.strokeWidth = 3f
        c.drawPath(path, stroke)
        fill.color = 0xFF2B2533.toInt()
        c.drawCircle(0f, 0f, r - 2f, fill)
        // Red speed arcs
        stroke.color = GameConfig.COLOR_RED
        stroke.strokeWidth = 4f
        c.drawArc(RectF(-r, -r, r, r), 20f, 110f, false, stroke)
        c.drawArc(RectF(-r, -r, r, r), 200f, 110f, false, stroke)
        stroke.color = Color.WHITE
        stroke.strokeWidth = 2f
        c.drawArc(RectF(-r + 6f, -r + 6f, r - 6f, r - 6f), 120f, 60f, false, stroke)
    }

    private fun drawRunner(c: Canvas, g: GameEngine, now: Float) {
        val p = g.player
        val phase = p.runPhase
        val legSwing = if (p.onGround) sin(phase) * 15f else -10f
        val armSwing = if (p.onGround) cos(phase) * 6f else 0f

        // Trailing black/red quills (Shadow's signature swept-back spines)
        val quillSets = listOf(
            floatArrayOf(-10f, -18f, -46f, -33f, -30f, -8f),
            floatArrayOf(-14f, -8f, -52f, -10f, -32f, 3f),
            floatArrayOf(-12f, -24f, -34f, -44f, -20f, -14f),
            floatArrayOf(-8f, -28f, -18f, -50f, -4f, -22f)
        )
        quillSets.forEachIndexed { idx, q ->
            path.reset()
            path.moveTo(q[0], q[1])
            path.lineTo(q[2], q[3])
            path.lineTo(q[4], q[5])
            path.close()
            fill.color = 0xFF111017.toInt()
            c.drawPath(path, fill)
            stroke.color = if (idx % 2 == 0) GameConfig.COLOR_RED else 0xFF6A1524.toInt()
            stroke.strokeWidth = 3f
            c.drawLine(q[0], q[1], q[2], q[3], stroke)
        }

        // Back leg + red shoe
        drawLeg(c, -8f - legSwing * 0.65f, 14f, GameConfig.COLOR_RED_DARK)
        // Body
        fill.color = 0xFF1A1822.toInt()
        c.drawOval(-17f, -14f, 18f, 19f, fill)
        fill.color = GameConfig.COLOR_RED
        c.drawRect(-4f, -10f, 9f, 11f, fill)
        // Front leg + red shoe
        drawLeg(c, 6f + legSwing, 14f, GameConfig.COLOR_RED)

        // Back arm
        stroke.color = 0xFF23202C.toInt()
        stroke.strokeWidth = 7f
        c.drawLine(-6f, -5f, -16f - armSwing, 7f, stroke)
        fill.color = 0xFFE8E4EC.toInt()
        c.drawCircle(-16f - armSwing, 8f, 5f, fill)

        // Head
        fill.color = 0xFF15131C.toInt()
        c.drawOval(-13f, -35f, 20f, -7f, fill)
        // Head quills with red tips
        path.reset()
        path.moveTo(-8f, -32f)
        path.lineTo(-36f, -42f)
        path.lineTo(-18f, -23f)
        path.close()
        fill.color = 0xFF111017.toInt()
        c.drawPath(path, fill)
        stroke.color = GameConfig.COLOR_RED
        stroke.strokeWidth = 3.5f
        c.drawLine(-10f, -31f, -34f, -41f, stroke)
        // Muzzle & nose
        fill.color = 0xFFF0DCC9.toInt()
        c.drawOval(0f, -22f, 18f, -9f, fill)
        fill.color = 0xFF111017.toInt()
        c.drawCircle(17f, -16f, 3.2f, fill)
        // Glowing red eyes
        fill.color = GameConfig.COLOR_RED
        path.reset()
        path.moveTo(2f, -27f)
        path.lineTo(11f, -25f)
        path.lineTo(3f, -22f)
        path.close()
        c.drawPath(path, fill)
        stroke.color = 0xFFFF8A96.toInt()
        stroke.strokeWidth = 1.2f
        c.drawLine(3f, -26f, 10f, -25f, stroke)

        // Rifle in hands
        c.save()
        c.translate(11f, -4f + armSwing * 0.3f)
        fill.color = 0xFF24212E.toInt()
        c.drawRect(-8f, -6f, 26f, 3f, fill)
        fill.color = 0xFF3D3748.toInt()
        c.drawRect(-4f, -10f, 12f, -5f, fill)
        fill.color = GameConfig.COLOR_RED
        c.drawRect(20f, -5f, 32f, 1f, fill)
        c.drawRect(3f, 3f, 8f, 12f, fill)
        stroke.color = GameConfig.COLOR_CYAN
        stroke.strokeWidth = 1.5f
        c.drawLine(6f, -10f, 10f, -10f, stroke)
        // White glove gripping the rifle
        fill.color = 0xFFF2EEF5.toInt()
        c.drawCircle(5f, 1f, 5.2f, fill)
        fill.color = GameConfig.COLOR_RED
        c.drawRect(1f, 4f, 9f, 7f, fill)
        // Muzzle flash
        if (p.shootFlash > 0f) {
            val f = p.shootFlash / 0.075f
            fill.color = 0xFFFFF2A0.toInt()
            path.reset()
            path.moveTo(32f, -2f)
            path.lineTo(56f * f + 28f, -13f * f)
            path.lineTo(48f * f + 30f, -2f)
            path.lineTo(58f * f + 28f, 9f * f)
            path.close()
            c.drawPath(path, fill)
            fill.color = GameConfig.COLOR_GOLD
            c.drawCircle(34f, -2f, 7f * f, fill)
        }
        c.restore()
    }

    private fun drawLeg(c: Canvas, footX: Float, hipY: Float, shoeColor: Int) {
        stroke.color = 0xFF1C1924.toInt()
        stroke.strokeWidth = 8f
        c.drawLine(0f, hipY - 2f, footX, hipY + 24f, stroke)
        // Red shoe with white strap and gold buckle
        fill.color = shoeColor
        c.drawRoundRect(RectF(footX - 8f, hipY + 20f, footX + 15f, hipY + 31f), 5f, 5f, fill)
        fill.color = 0xFFFFFFFF.toInt()
        c.drawRect(footX - 5f, hipY + 22f, footX + 10f, hipY + 25f, fill)
        fill.color = GameConfig.COLOR_GOLD
        c.drawRect(footX + 10f, hipY + 23f, footX + 13f, hipY + 26f, fill)
    }

    private fun drawParticles(c: Canvas, g: GameEngine) {
        for (p in g.particles) {
            val a = (255 * (p.life / p.maxLife)).toInt().coerceIn(0, 255)
            fill.color = p.color
            fill.alpha = a
            if (p.streak) {
                stroke.color = p.color
                stroke.alpha = a
                stroke.strokeWidth = p.size
                c.drawLine(p.x, p.y, p.x - p.vx * 0.025f, p.y - p.vy * 0.025f, stroke)
            } else {
                c.drawCircle(p.x, p.y, p.size * (p.life / p.maxLife), fill)
            }
        }
        fill.alpha = 255
        stroke.alpha = 255
    }

    private fun drawFloatingText(c: Canvas, g: GameEngine) {
        text.textAlign = Paint.Align.CENTER
        text.textSize = 22f
        for (f in g.floats) {
            text.color = f.color
            text.alpha = (255 * f.life / 0.9f).toInt().coerceIn(0, 255)
            c.drawText(f.text, f.x, f.y, text)
        }
        text.alpha = 255
    }

    private fun drawHud(c: Canvas, g: GameEngine, now: Float) {
        fill.color = 0xBB080611.toInt()
        c.drawRect(0f, 0f, g.viewW, 88f, fill)
        glowLine(c, 0f, 88f, g.viewW, 88f, GameConfig.COLOR_RED, 2f, 12f)

        text.textAlign = Paint.Align.LEFT
        text.color = GameConfig.COLOR_MUTED
        text.textSize = 16f
        c.drawText("СЧЁТ", 28f, 27f, text)
        text.color = Color.WHITE
        text.textSize = 34f
        c.drawText(g.score.toInt().toString().padStart(6, '0'), 28f, 60f, text)
        text.color = 0xAAFFD23F.toInt()
        text.textSize = 14f
        c.drawText("РЕКОРД ${g.bestScore.toInt()}", 28f, 80f, text)

        // Rings & speed
        val cx = g.viewW * 0.42f
        stroke.color = GameConfig.COLOR_GOLD
        stroke.strokeWidth = 4f
        c.drawOval(cx, 22f, cx + 18f, 48f, stroke)
        text.color = GameConfig.COLOR_GOLD
        text.textSize = 26f
        c.drawText("× ${g.ringsCollected}", cx + 28f, 44f, text)
        text.color = GameConfig.COLOR_MUTED
        text.textSize = 15f
        c.drawText("${g.speedKmh} КМ/Ч  •  ${g.distanceMeters} М", cx, 66f, text)

        // Chaos Boost gauge
        val gx = g.viewW - 268f
        val gy = 32f
        val gw = 238f
        val gh = 20f
        text.textAlign = Paint.Align.LEFT
        text.color = if (g.boostActive) GameConfig.COLOR_RED else GameConfig.COLOR_MUTED
        text.textSize = 15f
        val label = when {
            g.boostActive -> "CHAOS BOOST  АКТИВЕН!"
            g.chaos >= 100f -> "CHAOS BOOST  ГОТОВ!"
            else -> "CHAOS BOOST"
        }
        c.drawText(label, gx, gy - 8f, text)
        fill.color = 0xFF261627.toInt()
        c.drawRoundRect(RectF(gx, gy, gx + gw, gy + gh), 5f, 5f, fill)
        val ratio = (g.chaos / 100f).coerceIn(0f, 1f)
        if (ratio > 0f) {
            fill.shader = LinearGradient(
                gx, gy, gx + gw, gy,
                GameConfig.COLOR_RED, GameConfig.COLOR_GOLD, Shader.TileMode.CLAMP
            )
            fill.color = GameConfig.COLOR_RED
            c.drawRoundRect(RectF(gx, gy, gx + gw * ratio, gy + gh), 5f, 5f, fill)
            fill.shader = null
        }
        stroke.color = if (g.boostActive) GameConfig.COLOR_GOLD else GameConfig.COLOR_RED
        stroke.strokeWidth = 2f
        c.drawRoundRect(RectF(gx, gy, gx + gw, gy + gh), 5f, 5f, stroke)
        for (i in 1 until 10) {
            val sx = gx + gw * i / 10f
            stroke.color = 0x44000000
            stroke.strokeWidth = 2f
            c.drawLine(sx, gy, sx, gy + gh, stroke)
        }
        text.textAlign = Paint.Align.RIGHT
        text.color = GameConfig.COLOR_MUTED
        text.textSize = 14f
        c.drawText("${g.chaos.toInt()}%", gx + gw, gy + 42f, text)

        // Control hints at the bottom
        text.textSize = 15f
        text.alpha = (150 + 60 * sin(now * 3f)).toInt()
        text.textAlign = Paint.Align.LEFT
        text.color = GameConfig.COLOR_CYAN
        c.drawText("◀  ТАП: ПРЫЖОК / ДВОЙНОЙ ПРЫЖОК", 28f, g.viewH - 24f, text)
        text.textAlign = Paint.Align.RIGHT
        text.color = GameConfig.COLOR_RED
        c.drawText("ТАП: ОЧЕРЕДЬ ИЗ АВТОМАТА  ▶", g.viewW - 28f, g.viewH - 24f, text)
        text.alpha = 255
        stroke.color = 0x3328E7FF
        stroke.strokeWidth = 1f
        c.drawLine(g.viewW / 2f, g.viewH - 92f, g.viewW / 2f, g.viewH - 10f, stroke)
    }

    private fun drawGameOver(c: Canvas, g: GameEngine, now: Float) {
        fill.color = 0xD906040E.toInt()
        c.drawRect(0f, 0f, g.viewW, g.viewH, fill)

        // Glitch stripes
        for (i in 0..7) {
            val y = 120f + i * 74f + sin(now * 4f + i) * 8f
            fill.color = 0x18FF2A3C
            c.drawRect(0f, y, g.viewW, y + 3f, fill)
        }

        text.textAlign = Paint.Align.CENTER
        text.color = GameConfig.COLOR_RED
        text.textSize = 68f
        c.drawText("GAME OVER", g.viewW / 2f, 190f, text)
        text.color = GameConfig.COLOR_MUTED
        text.textSize = 20f
        c.drawText(g.deathReason, g.viewW / 2f, 228f, text)

        if (g.newRecord) {
            text.color = GameConfig.COLOR_GOLD
            text.textSize = 26f
            c.drawText("★ НОВЫЙ РЕКОРД ★", g.viewW / 2f, 272f, text)
        }

        val panelW = 520f
        val px = g.viewW / 2f - panelW / 2f
        fill.color = 0xCC160D22.toInt()
        c.drawRoundRect(RectF(px, 300f, px + panelW, 420f), 12f, 12f, fill)
        stroke.color = GameConfig.COLOR_CYAN
        stroke.strokeWidth = 2f
        c.drawRoundRect(RectF(px, 300f, px + panelW, 420f), 12f, 12f, stroke)

        text.textAlign = Paint.Align.LEFT
        text.color = GameConfig.COLOR_MUTED
        text.textSize = 17f
        c.drawText("СЧЁТ", px + 28f, 336f, text)
        c.drawText("РЕКОРД", px + 28f, 376f, text)
        c.drawText("КОЛЬЦА / ДИСТАНЦИЯ", px + 28f, 408f, text)
        text.textAlign = Paint.Align.RIGHT
        text.color = Color.WHITE
        text.textSize = 24f
        c.drawText(g.score.toInt().toString(), px + panelW - 28f, 338f, text)
        text.color = GameConfig.COLOR_GOLD
        c.drawText(g.bestScore.toInt().toString(), px + panelW - 28f, 378f, text)
        text.color = GameConfig.COLOR_CYAN
        text.textSize = 19f
        c.drawText("${g.ringsCollected}  /  ${g.distanceMeters} М", px + panelW - 28f, 408f, text)

        val r = g.restartButtonRect()
        val pulse = 0.5f + 0.5f * sin(now * 6f)
        fill.color = GameConfig.COLOR_RED
        c.drawRoundRect(r, 12f, 12f, fill)
        stroke.color = 0xFFAAAAAA.toInt()
        stroke.alpha = (120 + 135 * pulse).toInt()
        stroke.strokeWidth = 3f
        c.drawRoundRect(r, 12f, 12f, stroke)
        stroke.alpha = 255
        text.textAlign = Paint.Align.CENTER
        text.color = Color.WHITE
        text.textSize = 30f
        c.drawText("РЕСТАРТ", r.centerX(), r.centerY() + 10f, text)
        text.color = GameConfig.COLOR_MUTED
        text.textSize = 15f
        c.drawText("НАЖМИТЕ НА ЭКРАН ДЛЯ ПОВТОРА", g.viewW / 2f, r.bottom + 42f, text)
    }
}
