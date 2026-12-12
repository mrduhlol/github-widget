package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES20.*
import android.opengl.GLUtils
import android.os.SystemClock
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

internal object ShareVideoEncoder {
    fun encodeMp4(
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int = 30,
        frameCount: Int = 108,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        drawFrame: (Canvas, Float) -> Unit,
    ) {
        require(width > 0 && height > 0 && fps > 0 && frameCount > 0)
        val scale = min(1.0, 1920.0 / maxOf(width, height))
        fun aligned(size: Int) = ((size * scale).toInt() / 16 * 16).coerceAtLeast(16)
        val encW = aligned(width)
        val encH = aligned(height)
        val mime = MediaFormat.MIMETYPE_VIDEO_AVC
        val format = MediaFormat.createVideoFormat(mime, encW, encH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 12_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(mime)
        var surface: Surface? = null
        var muxer: MediaMuxer? = null
        var bitmap: Bitmap? = null
        val gl = QuadRenderer()
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val input = codec.createInputSurface().also { surface = it }
            gl.open(input, encW, encH)
            codec.start()
            val writer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = writer
            val drain = OutputDrain(codec, writer)
            val pixels = Bitmap.createBitmap(encW, encH, Bitmap.Config.ARGB_8888).also { bitmap = it }
            val canvas = Canvas(pixels)
            repeat(frameCount) { frame ->
                pixels.eraseColor(Color.TRANSPARENT)
                val saved = canvas.save()
                try {
                    drawFrame(canvas, frame.toFloat() / maxOf(1, frameCount - 1))
                } finally {
                    canvas.restoreToCount(saved)
                }
                gl.draw(pixels, frame * 1_000_000_000L / fps)
                drain.read(end = false)
                onProgress(frame + 1, frameCount)
            }
            codec.signalEndOfInputStream()
            drain.read(end = true)
            writer.stop()
        } finally {
            bitmap?.recycle()
            try {
                gl.close()
            } finally {
                try {
                    surface?.release()
                } finally {
                    try {
                        codec.release()
                    } finally {
                        muxer?.release()
                    }
                }
            }
        }
    }

    private class OutputDrain(val codec: MediaCodec, val muxer: MediaMuxer) {
        private val info = MediaCodec.BufferInfo()
        private var track = -1

        fun read(end: Boolean) {
            var lastOutput = SystemClock.elapsedRealtime()
            while (true) {
                val index = codec.dequeueOutputBuffer(info, if (end) 10_000L else 0L)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!end) return
                        check(SystemClock.elapsedRealtime() - lastOutput < 30_000) { "Encoder stalled at EOS" }
                    }
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                    }
                    index >= 0 -> {
                        lastOutput = SystemClock.elapsedRealtime()
                        try {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                val buffer = checkNotNull(codec.getOutputBuffer(index))
                                muxer.writeSampleData(track, buffer, info)
                            }
                        } finally {
                            codec.releaseOutputBuffer(index, false)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }
    }

    private class QuadRenderer {
        private val previousDisplay = eglGetCurrentDisplay()
        private val previousContext = eglGetCurrentContext()
        private val previousDraw = eglGetCurrentSurface(EGL_DRAW)
        private val previousRead = eglGetCurrentSurface(EGL_READ)
        private var display = EGL_NO_DISPLAY
        private var context = EGL_NO_CONTEXT
        private var window = EGL_NO_SURFACE
        private var current = false

        fun open(surface: Surface, width: Int, height: Int) {
            display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
            check(display != EGL_NO_DISPLAY && eglInitialize(display, null, 0, null, 0))
            val attributes = intArrayOf(
                EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
                EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8,
                EGLExt.EGL_RECORDABLE_ANDROID, 1, EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            check(eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0)
            context = eglCreateContext(display, configs[0], EGL_NO_CONTEXT, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE), 0)
            check(context != EGL_NO_CONTEXT)
            window = eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL_NONE), 0)
            check(window != EGL_NO_SURFACE && eglMakeCurrent(display, window, window, context))
            current = true
            glViewport(0, 0, width, height)
            val program = glCreateProgram()
            glAttachShader(program, shader(GL_VERTEX_SHADER, """
                attribute vec2 position;
                varying vec2 uv;
                void main() {
                    gl_Position = vec4(position, 0.0, 1.0);
                    uv = vec2(position.x, -position.y) * 0.5 + 0.5;
                }
            """))
            glAttachShader(program, shader(GL_FRAGMENT_SHADER, """
                precision mediump float;
                varying vec2 uv;
                uniform sampler2D frame;
                void main() { gl_FragColor = texture2D(frame, uv); }
            """))
            glLinkProgram(program)
            val status = IntArray(1)
            glGetProgramiv(program, GL_LINK_STATUS, status, 0)
            check(status[0] != 0) { glGetProgramInfoLog(program) }
            glUseProgram(program)
            val position = glGetAttribLocation(program, "position")
            val vertices = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
            vertices.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).position(0)
            val buffer = IntArray(1)
            glGenBuffers(1, buffer, 0)
            glBindBuffer(GL_ARRAY_BUFFER, buffer[0])
            glBufferData(GL_ARRAY_BUFFER, 32, vertices, GL_STATIC_DRAW)
            glEnableVertexAttribArray(position)
            glVertexAttribPointer(position, 2, GL_FLOAT, false, 0, 0)
            val texture = IntArray(1)
            glGenTextures(1, texture, 0)
            glBindTexture(GL_TEXTURE_2D, texture[0])
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        }

        fun draw(bitmap: Bitmap, ptsNs: Long) {
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
            check(glGetError() == GL_NO_ERROR) { "Could not draw video frame" }
            check(EGLExt.eglPresentationTimeANDROID(display, window, ptsNs))
            check(eglSwapBuffers(display, window))
        }

        fun close() {
            if (display == EGL_NO_DISPLAY) return
            if (current) {
                if (previousContext == EGL_NO_CONTEXT) {
                    eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
                } else {
                    eglMakeCurrent(previousDisplay, previousDraw, previousRead, previousContext)
                }
            }
            if (window != EGL_NO_SURFACE) eglDestroySurface(display, window)
            if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context)
            eglTerminate(display)
        }

        private fun shader(type: Int, source: String): Int {
            val id = glCreateShader(type)
            glShaderSource(id, source)
            glCompileShader(id)
            val status = IntArray(1)
            glGetShaderiv(id, GL_COMPILE_STATUS, status, 0)
            check(status[0] != 0) { glGetShaderInfoLog(id) }
            return id
        }
    }
}
