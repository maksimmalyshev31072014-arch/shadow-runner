package com.shadowrunner.game

import android.opengl.Matrix
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(o: Vec3): Vec3 { x = o.x; y = o.y; z = o.z; return this }
    fun set(nx: Float, ny: Float, nz: Float): Vec3 { x = nx; y = ny; z = nz; return this }
    fun add(o: Vec3): Vec3 { x += o.x; y += o.y; z += o.z; return this }
    fun addScaled(o: Vec3, s: Float): Vec3 { x += o.x * s; y += o.y * s; z += o.z * s; return this }
    fun sub(o: Vec3): Vec3 { x -= o.x; y -= o.y; z -= o.z; return this }
    fun mul(s: Float): Vec3 { x *= s; y *= s; z *= s; return this }
    fun len(): Float = sqrt(x * x + y * y + z * z)
    fun normalize(): Vec3 {
        val l = len()
        if (l > 0.0001f) { x /= l; y /= l; z /= l }
        return this
    }
    fun copy() = Vec3(x, y, z)
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
}

object Mat {
    fun perspective(out: FloatArray, fovDeg: Float, aspect: Float, near: Float, far: Float) {
        Matrix.perspectiveM(out, 0, fovDeg, aspect, near, far)
    }
    fun lookAt(out: FloatArray, eye: Vec3, center: Vec3, up: Vec3) {
        Matrix.setLookAtM(out, 0, eye.x, eye.y, eye.z, center.x, center.y, center.z, up.x, up.y, up.z)
    }
    fun identity(out: FloatArray) = Matrix.setIdentityM(out, 0)
    fun translate(m: FloatArray, x: Float, y: Float, z: Float) = Matrix.translateM(m, 0, x, y, z)
    fun rotate(m: FloatArray, angle: Float, x: Float, y: Float, z: Float) = Matrix.rotateM(m, 0, angle, x, y, z)
    fun scale(m: FloatArray, x: Float, y: Float, z: Float) = Matrix.scaleM(m, 0, x, y, z)
    fun multiply(out: FloatArray, a: FloatArray, b: FloatArray) = Matrix.multiplyMM(out, 0, a, 0, b, 0)
}

fun clamp(v: Float, lo: Float, hi: Float): Float = max(lo, min(hi, v))
fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
fun randRange(r: Random, a: Float, b: Float): Float = a + r.nextFloat() * (b - a)
