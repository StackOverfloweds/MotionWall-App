package com.example.motionwall

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Draws video frames onto [output] in one GPU pass, scaled without distortion. With [crop] the
 * video covers the whole surface, otherwise it is shown completely between black bars.
 *
 * This exists because Media3's own effects need several passes with full-size buffers, which
 * costs far too much battery for a wallpaper that is always on screen.
 */
class VideoFrameRenderer(
    private val output: Surface,
    private val outputWidth: Int,
    private val outputHeight: Int,
    private val crop: Boolean
) {
    private val thread = HandlerThread("VideoFrameRenderer").apply { start() }
    private val handler = Handler(thread.looper)
    private val frames = SurfaceTexture(false)

    /** The player must send its frames here. */
    val input = Surface(frames)

    // Everything below is only used on the renderer thread.
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var scaleLocation = 0
    private var textureMatrixLocation = 0
    private val textureMatrix = FloatArray(16)
    private var videoAspectRatio = 0f
    private var isReady = false
    private var hasFrame = false

    init {
        handler.post {
            try {
                createContext()
                createProgram()
                isReady = true
            } catch (error: RuntimeException) {
                Log.e(TAG, "The GPU cannot draw the wallpaper", error)
            }
        }
        frames.setOnFrameAvailableListener({ onFrameAvailable() }, handler)
    }

    /** Sets the shape of the upright video and, if known, its [frameRate] (0 otherwise). */
    fun setVideoFormat(aspectRatio: Float, frameRate: Float) {
        handler.post {
            videoAspectRatio = aspectRatio
            if (hasFrame) draw()

            // Lets a 120 Hz screen slow down to match the video.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && frameRate > 0 && output.isValid) {
                output.setFrameRate(frameRate, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
            }
        }
    }

    /** Stops drawing. Release the player first; [output] is no longer used on return. */
    fun release() {
        handler.post {
            frames.setOnFrameAvailableListener(null)
            isReady = false
            destroyContext()
            input.release()
            frames.release()
        }
        thread.quitSafely()
        thread.join()
    }

    private fun onFrameAvailable() {
        if (!isReady) return

        frames.updateTexImage()
        frames.getTransformMatrix(textureMatrix)
        hasFrame = true
        draw()
    }

    private fun draw() {
        if (!isReady || videoAspectRatio <= 0f) return

        // Relative width of the video when it is exactly as high as the surface.
        val relativeWidth = videoAspectRatio * outputHeight / outputWidth
        val matchWidth = (relativeWidth > 1f) != crop
        val scaleX = if (matchWidth) 1f else relativeWidth
        val scaleY = if (matchWidth) 1f / relativeWidth else 1f

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUniform2f(scaleLocation, scaleX, scaleY)
        GLES20.glUniformMatrix4fv(textureMatrixLocation, 1, false, textureMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        EGL14.eglSwapBuffers(display, window)
    }

    private fun createContext() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize failed" }

        val configs = arrayOfNulls<EGLConfig>(1)
        val configCount = IntArray(1)
        val configAttributes = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_NONE
        )
        check(
            EGL14.eglChooseConfig(display, configAttributes, 0, configs, 0, 1, configCount, 0) &&
                configCount[0] > 0
        ) { "No EGL config" }

        context = EGL14.eglCreateContext(
            display,
            configs[0],
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
            0
        )
        window = EGL14.eglCreateWindowSurface(
            display,
            configs[0],
            output,
            intArrayOf(EGL14.EGL_NONE),
            0
        )
        check(EGL14.eglMakeCurrent(display, window, window, context)) { "eglMakeCurrent failed" }
    }

    private fun createProgram() {
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER))
        GLES20.glAttachShader(program, compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER))
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { GLES20.glGetProgramInfoLog(program) }
        GLES20.glUseProgram(program)

        scaleLocation = GLES20.glGetUniformLocation(program, "uScale")
        textureMatrixLocation = GLES20.glGetUniformLocation(program, "uTextureMatrix")

        val corners = ByteBuffer.allocateDirect(CORNERS.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(CORNERS)
        corners.position(0)
        // Stored on the GPU, because GL does not keep the Java buffer from being freed.
        val buffers = IntArray(1)
        GLES20.glGenBuffers(1, buffers, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[0])
        GLES20.glBufferData(
            GLES20.GL_ARRAY_BUFFER,
            corners.capacity() * Float.SIZE_BYTES,
            corners,
            GLES20.GL_STATIC_DRAW
        )
        val cornerLocation = GLES20.glGetAttribLocation(program, "aCorner")
        GLES20.glEnableVertexAttribArray(cornerLocation)
        GLES20.glVertexAttribPointer(cornerLocation, 2, GLES20.GL_FLOAT, false, 0, 0)

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        frames.attachToGLContext(textures[0])
        for (filter in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) {
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                filter,
                GLES20.GL_LINEAR
            )
        }

        GLES20.glViewport(0, 0, outputWidth, outputHeight)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { GLES20.glGetShaderInfoLog(shader) }
        return shader
    }

    private fun destroyContext() {
        if (display == EGL14.EGL_NO_DISPLAY) return

        EGL14.eglMakeCurrent(
            display,
            EGL14.EGL_NO_SURFACE,
            EGL14.EGL_NO_SURFACE,
            EGL14.EGL_NO_CONTEXT
        )
        if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window)
        // Also frees the program, the buffer and the texture.
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
    }

    private companion object {
        const val TAG = "VideoFrameRenderer"

        // Lower left, lower right, upper left, upper right.
        val CORNERS = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)

        const val VERTEX_SHADER = """
            attribute vec2 aCorner;
            uniform vec2 uScale;
            uniform mat4 uTextureMatrix;
            varying highp vec2 vTexture;
            void main() {
                gl_Position = vec4(aCorner * uScale, 0.0, 1.0);
                vTexture = (uTextureMatrix * vec4(aCorner * 0.5 + 0.5, 0.0, 1.0)).xy;
            }
        """

        const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uFrame;
            varying highp vec2 vTexture;
            void main() {
                gl_FragColor = texture2D(uFrame, vTexture);
            }
        """
    }
}
