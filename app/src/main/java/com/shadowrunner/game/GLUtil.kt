package com.shadowrunner.game

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object GLUtil {
    fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw RuntimeException("Shader compile error: $log")
        }
        return shader
    }

    fun linkProgram(vs: String, fs: String): Int {
        val v = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v)
        GLES20.glAttachShader(p, f)
        GLES20.glLinkProgram(p)
        val status = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(p)
            GLES20.glDeleteProgram(p)
            throw RuntimeException("Program link error: $log")
        }
        GLES20.glDeleteShader(v)
        GLES20.glDeleteShader(f)
        return p
    }

    fun floatBuffer(data: FloatArray): FloatBuffer {
        val bb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(data)
        fb.position(0)
        return fb
    }

    fun loadTexture(bitmap: Bitmap): Int {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        return tex[0]
    }
}

class Mesh(
    val vertices: FloatArray, // pos(3) normal(3) uv(2)
    val vertexCount: Int
) {
    val buffer: FloatBuffer = GLUtil.floatBuffer(vertices)
    val stride = 8 * 4
}

object MeshFactory {
    // Cube centered at origin, size 2 (from -1 to 1)
    fun cube(): Mesh {
        // Each face: 2 triangles, 6 vertices, with normals and uv
        val data = ArrayList<Float>()
        fun face(nx: Float, ny: Float, nz: Float, corners: FloatArray) {
            // corners: 4 corners * 3 floats, in order a,b,c,d
            val uvs = floatArrayOf(0f,0f, 1f,0f, 1f,1f, 0f,0f, 1f,1f, 0f,1f)
            val idx = intArrayOf(0,1,2, 0,2,3)
            for (i in idx.indices) {
                val ci = idx[i] * 3
                data.add(corners[ci]); data.add(corners[ci+1]); data.add(corners[ci+2])
                data.add(nx); data.add(ny); data.add(nz)
                data.add(uvs[i*2]); data.add(uvs[i*2+1])
            }
        }
        val p = 1f
        // front (z+)
        face(0f,0f,1f, floatArrayOf(-p,-p,p, p,-p,p, p,p,p, -p,p,p))
        // back (z-)
        face(0f,0f,-1f, floatArrayOf(p,-p,-p, -p,-p,-p, -p,p,-p, p,p,-p))
        // left (x-)
        face(-1f,0f,0f, floatArrayOf(-p,-p,-p, -p,-p,p, -p,p,p, -p,p,-p))
        // right (x+)
        face(1f,0f,0f, floatArrayOf(p,-p,p, p,-p,-p, p,p,-p, p,p,p))
        // top (y+)
        face(0f,1f,0f, floatArrayOf(-p,p,p, p,p,p, p,p,-p, -p,p,-p))
        // bottom (y-)
        face(0f,-1f,0f, floatArrayOf(-p,-p,-p, p,-p,-p, p,-p,p, -p,-p,p))
        return Mesh(data.toFloatArray(), data.size / 8)
    }

    fun sphere(stacks: Int = 20, slices: Int = 24): Mesh {
        val data = ArrayList<Float>()
        fun vertex(u: Float, v: Float) {
            val theta = u * 2f * PI.toFloat()
            val phi = v * PI.toFloat()
            val sx = cos(theta) * sin(phi)
            val sy = cos(phi)
            val sz = sin(theta) * sin(phi)
            data.add(sx); data.add(sy); data.add(sz) // pos (radius 1)
            data.add(sx); data.add(sy); data.add(sz) // normal
            data.add(u); data.add(1f - v)            // uv
        }
        for (i in 0 until stacks) {
            val v0 = i.toFloat() / stacks
            val v1 = (i + 1).toFloat() / stacks
            for (j in 0 until slices) {
                val u0 = j.toFloat() / slices
                val u1 = (j + 1).toFloat() / slices
                // two triangles
                vertex(u0, v0); vertex(u1, v0); vertex(u1, v1)
                vertex(u0, v0); vertex(u1, v1); vertex(u0, v1)
            }
        }
        return Mesh(data.toFloatArray(), data.size / 8)
    }

    // Flat quad on XY plane centered, facing +Z, size 2x2
    fun quad(): Mesh {
        val p = 1f
        val data = floatArrayOf(
            -p,-p,0f, 0f,0f,1f, 0f,0f,
             p,-p,0f, 0f,0f,1f, 1f,0f,
             p, p,0f, 0f,0f,1f, 1f,1f,
            -p,-p,0f, 0f,0f,1f, 0f,0f,
             p, p,0f, 0f,0f,1f, 1f,1f,
            -p, p,0f, 0f,0f,1f, 0f,1f,
        )
        return Mesh(data, 6)
    }
}
