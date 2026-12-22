package com.gray.player.player

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The drawing half of [Reel]: shrinks decoder frames into textures and puts them on [target]. One thread only. */
internal class ReelGl(private val target: Surface, private val width: Int, private val height: Int) {
    private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val egl: android.opengl.EGLContext
    private val window: android.opengl.EGLSurface

    /** Where the decoder's frames arrive. */
    val input: Int
    private val shrink: Int
    private val copy: Int
    private val frameBuffer: Int
    private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }
    private val matrix = FloatArray(16)

    init {
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "EGL" }
        val attributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0) { "EGL config" }
        config = configs[0]!!
        egl = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        window = EGL14.eglCreateWindowSurface(display, config, target, intArrayOf(EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, window, window, egl)) { "EGL surface" }
        EGL14.eglSwapInterval(display, 0) // never wait for the screen; decoding shares this thread

        shrink = program(
            "uniform mat4 m; attribute vec2 p; varying vec2 t; void main() { gl_Position = vec4(p, 0., 1.); t = (m * vec4(p * .5 + .5, 0., 1.)).xy; }",
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying highp vec2 t; uniform samplerExternalOES s; void main() { gl_FragColor = vec4(texture2D(s, t).rgb, 1.); }",
        )
        copy = program(
            "attribute vec2 p; varying vec2 t; void main() { gl_Position = vec4(p, 0., 1.); t = p * .5 + .5; }",
            "precision mediump float; varying highp vec2 t; uniform sampler2D s; void main() { gl_FragColor = texture2D(s, t); }",
        )
        input = texture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        frameBuffer = IntArray(1).also { GLES20.glGenFramebuffers(1, it, 0) }[0]
    }

    fun newFrame(): Int = texture(GLES20.GL_TEXTURE_2D).also {
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        check(GLES20.glGetError() == GLES20.GL_NO_ERROR) { "Out of graphics memory" }
    }

    /** Copies the frame now on [input] into [frame]. */
    fun keep(from: SurfaceTexture, frame: Int) {
        from.getTransformMatrix(matrix)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frameBuffer)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, frame, 0)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glUseProgram(shrink)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(shrink, "m"), 1, false, matrix, 0)
        draw(shrink, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, input)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glFlush()
    }

    fun present(frame: Int) {
        val size = IntArray(2)
        EGL14.eglQuerySurface(display, window, EGL14.EGL_WIDTH, size, 0)
        EGL14.eglQuerySurface(display, window, EGL14.EGL_HEIGHT, size, 1)
        GLES20.glViewport(0, 0, size[0], size[1])
        GLES20.glUseProgram(copy)
        draw(copy, GLES20.GL_TEXTURE_2D, frame)
        EGL14.eglSwapBuffers(display, window)
    }

    /** See-through again, so the player's own picture shows. */
    fun clear() {
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        EGL14.eglSwapBuffers(display, window)
    }

    fun release() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, window)
        EGL14.eglDestroyContext(display, egl) // takes the textures with it
        EGL14.eglReleaseThread()
        target.release()
    }

    private fun draw(program: Int, kind: Int, texture: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(kind, texture)
        val p = GLES20.glGetAttribLocation(program, "p")
        GLES20.glEnableVertexAttribArray(p)
        GLES20.glVertexAttribPointer(p, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun texture(kind: Int): Int {
        val id = IntArray(1).also { GLES20.glGenTextures(1, it, 0) }[0]
        GLES20.glBindTexture(kind, id)
        GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return id
    }

    private fun program(vertex: String, fragment: String): Int {
        val id = GLES20.glCreateProgram()
        for ((kind, source) in listOf(GLES20.GL_VERTEX_SHADER to vertex, GLES20.GL_FRAGMENT_SHADER to fragment)) {
            val shader = GLES20.glCreateShader(kind)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            GLES20.glAttachShader(id, shader)
        }
        GLES20.glLinkProgram(id)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, linked, 0)
        check(linked[0] == GLES20.GL_TRUE) { "Shader: " + GLES20.glGetProgramInfoLog(id) }
        return id
    }
}
