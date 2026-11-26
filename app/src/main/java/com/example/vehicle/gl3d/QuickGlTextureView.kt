package com.example.vehicle.gl3d

import android.content.Context
import android.graphics.SurfaceTexture
import android.view.TextureView
import java.util.concurrent.locks.ReentrantLock
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.egl.EGLSurface
import kotlin.concurrent.withLock

/**
 * TextureView-backed OpenGL ES 2.0 viewport for Android 7.1.2 (API 25) + Jetpack Compose.
 * Unlike SurfaceView/GLSurfaceView, TextureView composites inside Compose's normal layer tree,
 * never vanishes under sibling background/ripple invalidations, and respects RoundedCornerShape clips.
 */
class QuickGlTextureView(
    context: Context,
    private val renderer: QuickGlbRenderer,
    private val onError: (String) -> Unit
) : TextureView(context), TextureView.SurfaceTextureListener {

    private var glThread: GlThread? = null

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    fun requestRender() {
        glThread?.requestRender()
    }

    fun setContinuousRender(enabled: Boolean) {
        glThread?.setContinuous(enabled)
    }

    fun onPauseRender() {
        glThread?.setPaused(true)
    }

    fun onResumeRender() {
        glThread?.setPaused(false)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        stopThread()
        val thread = GlThread(surface, width, height, renderer, onError)
        glThread = thread
        thread.start()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        glThread?.onResize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stopThread()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun stopThread() {
        glThread?.requestExitAndWait()
        glThread = null
    }

    private class GlThread(
        private val surfaceTexture: SurfaceTexture,
        initialWidth: Int,
        initialHeight: Int,
        private val renderer: QuickGlbRenderer,
        private val onError: (String) -> Unit
    ) : Thread("QuickGlbTextureThread") {

        private val lock = ReentrantLock()
        private val wakeCond = lock.newCondition()

        private var width = initialWidth
        private var height = initialHeight
        private var sizeChanged = true
        private var renderPending = true
        private var continuous = false
        private var paused = false
        private var shouldExit = false

        private var egl: EGL10? = null
        private var eglDisplay: EGLDisplay = EGL10.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL10.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL10.EGL_NO_SURFACE

        fun requestRender() {
            lock.withLock {
                renderPending = true
                wakeCond.signalAll()
            }
        }

        fun setContinuous(enabled: Boolean) {
            lock.withLock {
                if (continuous != enabled) {
                    continuous = enabled
                    wakeCond.signalAll()
                }
            }
        }

        fun setPaused(pause: Boolean) {
            lock.withLock {
                if (paused != pause) {
                    paused = pause
                    if (!pause) renderPending = true
                    wakeCond.signalAll()
                }
            }
        }

        fun onResize(newW: Int, newH: Int) {
            lock.withLock {
                width = newW.coerceAtLeast(1)
                height = newH.coerceAtLeast(1)
                sizeChanged = true
                renderPending = true
                wakeCond.signalAll()
            }
        }

        fun requestExitAndWait() {
            lock.withLock {
                shouldExit = true
                wakeCond.signalAll()
            }
            try {
                join(800L)
            } catch (_: InterruptedException) {
                currentThread().interrupt()
            }
        }

        override fun run() {
            try {
                initEgl()
                renderer.onSurfaceCreated()
                var lastDrawMs = 0L

                while (true) {
                    var doResize = false
                    var w = 1
                    var h = 1
                    var isCont = false

                    lock.withLock {
                        while (!shouldExit && (paused || (!renderPending && !continuous))) {
                            wakeCond.await()
                        }
                        if (shouldExit) return
                        doResize = sizeChanged
                        sizeChanged = false
                        w = width
                        h = height
                        renderPending = false
                        isCont = continuous
                    }

                    val nowMs = System.currentTimeMillis()
                    val elapsed = nowMs - lastDrawMs
                    if (elapsed < 32L && !doResize) {
                        try {
                            sleep(32L - elapsed)
                        } catch (_: InterruptedException) {
                            // Ignore wakeup
                        }
                    }

                    if (doResize) {
                        renderer.onSurfaceChanged(w, h)
                    }
                    renderer.onDrawFrame()
                    lastDrawMs = System.currentTimeMillis()
                    egl?.eglSwapBuffers(eglDisplay, eglSurface)
                }
            } catch (t: Throwable) {
                onError(t.message ?: t.javaClass.simpleName)
            } finally {
                cleanupEgl()
            }
        }

        private fun initEgl() {
            val eglInstance = javax.microedition.khronos.egl.EGLContext.getEGL() as EGL10
            egl = eglInstance

            val display = eglInstance.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
            if (display == EGL10.EGL_NO_DISPLAY) {
                throw IllegalStateException("eglGetDisplay failed")
            }
            eglDisplay = display

            val version = IntArray(2)
            if (!eglInstance.eglInitialize(display, version)) {
                throw IllegalStateException("eglInitialize failed")
            }

            val config: EGLConfig = SafeMsaaOrStandardEglConfigChooser().chooseConfig(eglInstance, display)
            val contextAttribs = intArrayOf(0x3098 /* EGL_CONTEXT_CLIENT_VERSION */, 2, EGL10.EGL_NONE)
            val context = eglInstance.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, contextAttribs)
            if (context == null || context == EGL10.EGL_NO_CONTEXT) {
                throw IllegalStateException("eglCreateContext(ES2) failed: 0x${eglInstance.eglGetError().toString(16)}")
            }
            eglContext = context

            val surface = eglInstance.eglCreateWindowSurface(display, config, surfaceTexture, null)
            if (surface == null || surface == EGL10.EGL_NO_SURFACE) {
                throw IllegalStateException("eglCreateWindowSurface failed: 0x${eglInstance.eglGetError().toString(16)}")
            }
            eglSurface = surface

            if (!eglInstance.eglMakeCurrent(display, surface, surface, context)) {
                throw IllegalStateException("eglMakeCurrent failed: 0x${eglInstance.eglGetError().toString(16)}")
            }
        }

        private fun cleanupEgl() {
            val e = egl ?: return
            try {
                if (eglDisplay != EGL10.EGL_NO_DISPLAY && eglContext != EGL10.EGL_NO_CONTEXT && eglSurface != EGL10.EGL_NO_SURFACE) {
                    e.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
                    renderer.releaseGlResources()
                }
            } catch (_: Throwable) {
            }
            try {
                if (eglDisplay != EGL10.EGL_NO_DISPLAY) {
                    e.eglMakeCurrent(eglDisplay, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
                    if (eglSurface != EGL10.EGL_NO_SURFACE) e.eglDestroySurface(eglDisplay, eglSurface)
                    if (eglContext != EGL10.EGL_NO_CONTEXT) e.eglDestroyContext(eglDisplay, eglContext)
                    e.eglTerminate(eglDisplay)
                }
            } catch (_: Throwable) {
            } finally {
                eglSurface = EGL10.EGL_NO_SURFACE
                eglContext = EGL10.EGL_NO_CONTEXT
                eglDisplay = EGL10.EGL_NO_DISPLAY
            }
        }
    }
}
