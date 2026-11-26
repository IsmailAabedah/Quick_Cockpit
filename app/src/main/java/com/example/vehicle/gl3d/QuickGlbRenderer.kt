package com.example.vehicle.gl3d

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.vehicle.DiagnosticCenter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SafeMsaaOrStandardEglConfigChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val count = IntArray(1)
        val configs = arrayOfNulls<EGLConfig>(16)

        // Direct hardware ES 2.0 RGBA8888 without 4x MSAA avoids fillrate bottlenecks on Android 7.1.2 GPUs
        val standardSpec = intArrayOf(
            EGL10.EGL_RED_SIZE, 8,
            EGL10.EGL_GREEN_SIZE, 8,
            EGL10.EGL_BLUE_SIZE, 8,
            EGL10.EGL_ALPHA_SIZE, 8,
            EGL10.EGL_DEPTH_SIZE, 16,
            EGL10.EGL_RENDERABLE_TYPE, 4, // EGL_OPENGL_ES2_BIT
            EGL10.EGL_NONE
        )
        if (egl.eglChooseConfig(display, standardSpec, configs, configs.size, count) && count[0] > 0) {
            configs[0]?.let { return it }
        }

        val fallback565 = intArrayOf(
            EGL10.EGL_RED_SIZE, 5,
            EGL10.EGL_GREEN_SIZE, 6,
            EGL10.EGL_BLUE_SIZE, 5,
            EGL10.EGL_DEPTH_SIZE, 16,
            EGL10.EGL_RENDERABLE_TYPE, 4,
            EGL10.EGL_NONE
        )
        if (egl.eglChooseConfig(display, fallback565, configs, configs.size, count) && count[0] > 0) {
            configs[0]?.let { return it }
        }
        throw IllegalStateException("No compatible OpenGL ES 2.0 EGLConfig found")
    }
}

class QuickGlbRenderer(
    private val scene: GlbLightweightScene,
    private val diagnostics: DiagnosticCenter?,
    private val onGlError: (String) -> Unit
) {

    private class GpuBatch(
        val panelGroup: RigidPanelGroup,
        val wheelNodeIndex: Int,
        val material: GlbMaterial,
        val surfaceType: SurfaceShaderType,
        val vertexVbo: Int,
        val indexVbo: Int,
        val indexCount: Int
    )

    private val asset = scene.sourceAsset
    private val evaluator = GlbSkinAndAnimationEvaluator(asset)

    @Volatile var targetPose: VehiclePanelPose = VehiclePanelPose()
    @Volatile var targetLights: VehicleLightingUniforms = VehicleLightingUniforms()
    @Volatile var speedKmh: Int = 0
    @Volatile var isReverse: Boolean = false
    @Volatile var animationsEnabled: Boolean = true
    @Volatile var cameraYawDeg: Float = -46f
    @Volatile var cameraPitchDeg: Float = 22f
    @Volatile var cameraDistance: Float = 4.35f

    private var viewportAspect: Float = 1.15f

    private var program = 0
    private var floorProgram = 0
    private var glReady = false

    private var uMvpLoc = -1
    private var uModelLoc = -1
    private var uCamPosLoc = -1
    private var uBaseColorLoc = -1
    private var uMetallicLoc = -1
    private var uRoughnessLoc = -1
    private var uEmissiveLoc = -1
    private var uSurfaceTypeLoc = -1
    private var uTexLoc = -1
    private var uHeadlightGlowLoc = -1
    private var uLeftIndGlowLoc = -1
    private var uRightIndGlowLoc = -1
    private var uTaillightGlowLoc = -1
    private var uBrakeGlowLoc = -1
    private var uReverseGlowLoc = -1

    private var aPosLoc = -1
    private var aNormLoc = -1
    private var aTexLoc = -1
    private var aColorLoc = -1
    private var aLampGroupLoc = -1

    private var floorVbo = 0
    private var uFloorMvpLoc = -1
    private var uFloorHeadLoc = -1
    private var uFloorLeftIndLoc = -1
    private var uFloorRightIndLoc = -1
    private var uFloorBrakeLoc = -1
    private var uFloorReverseLoc = -1
    private var aFloorPosLoc = -1

    private var whiteTextureId = 0
    private var imageTextures: IntArray = IntArray(0)
    private val allocatedBufferIds = ArrayList<Int>(96)
    private val opaqueBodyBatches = ArrayList<GpuBatch>()
    private val blendBodyBatches = ArrayList<GpuBatch>()
    private val wheelBatches = ArrayList<GpuBatch>()

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val cameraPos = FloatArray(3)

    fun onSurfaceCreated() {
        try {
            glReady = false
            releaseGlResources()

            val vendor = GLES20.glGetString(GLES20.GL_VENDOR) ?: "Unknown"
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "Unknown"
            val version = GLES20.glGetString(GLES20.GL_VERSION) ?: "OpenGL ES 2.0"
            val glsl = GLES20.glGetString(GLES20.GL_SHADING_LANGUAGE_VERSION) ?: "1.00"
            val maxUni = IntArray(1)
            val maxTex = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_VERTEX_UNIFORM_VECTORS, maxUni, 0)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0)

            GlGpuCapabilityProbe.reportGlContextReady(
                vendor = vendor,
                renderer = renderer,
                version = version,
                shadingLanguageVersion = glsl,
                maxVertexUniformVectors = maxUni[0],
                maxTextureSize = maxTex[0],
                diagnostics = diagnostics
            )

            GLES20.glClearColor(0.047f, 0.071f, 0.114f, 1.0f)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthFunc(GLES20.GL_LEQUAL)

            program = buildProgram(CAR_VERTEX_SHADER, CAR_FRAGMENT_SHADER)
            floorProgram = buildProgram(FLOOR_VERTEX_SHADER, FLOOR_FRAGMENT_SHADER)
            bindUniformAndAttributeLocations()
            uploadTextures()
            uploadFloorPad()
            uploadStaticLightweightBatches()

            evaluator.evaluate(targetPose)
            glReady = true
        } catch (t: Throwable) {
            glReady = false
            val msg = t.message ?: t.javaClass.simpleName
            GlGpuCapabilityProbe.reportFallback(msg, diagnostics)
            onGlError(msg)
        }
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        if (!glReady) return
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, safeW, safeH)
        val aspect = safeW.toFloat() / safeH.toFloat()
        viewportAspect = aspect
        Matrix.perspectiveM(projMatrix, 0, 38f, aspect, 0.2f, 45f)
    }

    fun onDrawFrame() {
        if (!glReady) return
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // Wheels remain cleanly static per user preference to eliminate continuous idle redraws while driving
        evaluator.evaluate(targetPose.copy(wheelSpinAngleRad = 0f))

        // Camera orbit around vehicle center with automatic aspect-ratio framing
        val yawRad = (cameraYawDeg * PI / 180.0).toFloat()
        val pitchRad = (cameraPitchDeg.coerceIn(5f, 58f) * PI / 180.0).toFloat()
        val targetX = 0f
        val targetY = -0.02f
        val targetZ = -0.04f
        val tanHalfFovY = 0.3443f // tan(38 deg / 2)
        val safeAspect = viewportAspect.coerceAtLeast(0.45f)
        val minDistForWidth = 2.08f / (safeAspect * tanHalfFovY)
        val minDistForHeight = 1.24f / tanHalfFovY
        val effectiveDist = maxOf(cameraDistance, minDistForWidth, minDistForHeight).coerceAtMost(10.5f)
        val cosP = cos(pitchRad)
        val eyeX = targetX + effectiveDist * cosP * sin(yawRad)
        val eyeY = targetY + effectiveDist * sin(pitchRad)
        val eyeZ = targetZ - effectiveDist * cosP * cos(yawRad)
        cameraPos[0] = eyeX; cameraPos[1] = eyeY; cameraPos[2] = eyeZ

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, targetX, targetY, targetZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val lights = targetLights

        // 1. Draw studio floor with subtle light reflections
        drawStudioFloorPad(lights)

        // 2. Bind car shader & live lighting uniforms
        GLES20.glUseProgram(program)
        GLES20.glUniform3f(uCamPosLoc, cameraPos[0], cameraPos[1], cameraPos[2])
        GLES20.glUniform1f(uHeadlightGlowLoc, lights.headlightGlow)
        GLES20.glUniform1f(uLeftIndGlowLoc, lights.leftIndicatorGlow)
        GLES20.glUniform1f(uRightIndGlowLoc, lights.rightIndicatorGlow)
        GLES20.glUniform1f(uTaillightGlowLoc, lights.taillightGlow)
        GLES20.glUniform1f(uBrakeGlowLoc, lights.brakeGlow)
        GLES20.glUniform1f(uReverseGlowLoc, lights.reverseGlow)

        // 3. Draw opaque body & rigid panel batches (zero CPU skinning!)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        var lastGroup: RigidPanelGroup? = null
        for (i in 0 until opaqueBodyBatches.size) {
            val batch = opaqueBodyBatches[i]
            if (batch.panelGroup != lastGroup) {
                lastGroup = batch.panelGroup
                evaluator.getRigidPanelMatrixCopy(batch.panelGroup, modelMatrix)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
                GLES20.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
                GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
            }
            drawBatch(batch)
        }

        // 4. Draw all 4 wheel meshes cleanly at their live wheel node world matrices
        var lastWheelNode = -999
        for (i in 0 until wheelBatches.size) {
            val batch = wheelBatches[i]
            val wn = batch.wheelNodeIndex
            if (wn >= 0) {
                if (wn != lastWheelNode) {
                    lastWheelNode = wn
                    evaluator.getWorldMatrixCopy(wn, modelMatrix)
                    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
                    GLES20.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
                    GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
                }
                drawBatch(batch)
            }
        }

        // 5. Draw translucent glass & lamp lenses cleanly over interior & rigid panels
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        lastGroup = null
        for (i in 0 until blendBodyBatches.size) {
            val batch = blendBodyBatches[i]
            if (batch.panelGroup != lastGroup) {
                lastGroup = batch.panelGroup
                evaluator.getRigidPanelMatrixCopy(batch.panelGroup, modelMatrix)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
                GLES20.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
                GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
            }
            drawBatch(batch)
        }
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawStudioFloorPad(lights: VehicleLightingUniforms) {
        GLES20.glUseProgram(floorProgram)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        GLES20.glUniformMatrix4fv(uFloorMvpLoc, 1, false, vpMatrix, 0)
        GLES20.glUniform1f(uFloorHeadLoc, lights.headlightGlow)
        GLES20.glUniform1f(uFloorLeftIndLoc, lights.leftIndicatorGlow)
        GLES20.glUniform1f(uFloorRightIndLoc, lights.rightIndicatorGlow)
        GLES20.glUniform1f(uFloorBrakeLoc, lights.brakeGlow.coerceAtLeast(if (lights.taillightGlow > 0.5f) 0.45f else 0f))
        GLES20.glUniform1f(uFloorReverseLoc, lights.reverseGlow)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, floorVbo)
        GLES20.glEnableVertexAttribArray(aFloorPosLoc)
        GLES20.glVertexAttribPointer(aFloorPosLoc, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aFloorPosLoc)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawBatch(batch: GpuBatch) {
        val mat = batch.material
        if (mat.doubleSided) {
            GLES20.glDisable(GLES20.GL_CULL_FACE)
        } else {
            GLES20.glEnable(GLES20.GL_CULL_FACE)
            GLES20.glCullFace(GLES20.GL_BACK)
        }

        val bc = mat.baseColorFactor
        GLES20.glUniform4f(uBaseColorLoc, bc[0], bc[1], bc[2], bc[3])
        GLES20.glUniform1f(uMetallicLoc, mat.metallicFactor)
        GLES20.glUniform1f(uRoughnessLoc, mat.roughnessFactor)
        val em = mat.emissiveFactor
        GLES20.glUniform3f(uEmissiveLoc, em[0], em[1], em[2])
        GLES20.glUniform1f(uSurfaceTypeLoc, batch.surfaceType.id)

        val texId = if (mat.baseColorImageIndex in imageTextures.indices) {
            imageTextures[mat.baseColorImageIndex]
        } else {
            whiteTextureId
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(uTexLoc, 0)

        val strideBytes = GlbSkinAndAnimationEvaluator.FLOATS_PER_VERTEX * 4
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, batch.vertexVbo)
        GLES20.glEnableVertexAttribArray(aPosLoc)
        GLES20.glVertexAttribPointer(aPosLoc, 3, GLES20.GL_FLOAT, false, strideBytes, 0)
        GLES20.glEnableVertexAttribArray(aNormLoc)
        GLES20.glVertexAttribPointer(aNormLoc, 3, GLES20.GL_FLOAT, false, strideBytes, 12)
        GLES20.glEnableVertexAttribArray(aTexLoc)
        GLES20.glVertexAttribPointer(aTexLoc, 2, GLES20.GL_FLOAT, false, strideBytes, 24)
        GLES20.glEnableVertexAttribArray(aColorLoc)
        GLES20.glVertexAttribPointer(aColorLoc, 4, GLES20.GL_FLOAT, false, strideBytes, 32)
        GLES20.glEnableVertexAttribArray(aLampGroupLoc)
        GLES20.glVertexAttribPointer(aLampGroupLoc, 1, GLES20.GL_FLOAT, false, strideBytes, 48)

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, batch.indexVbo)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, batch.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private fun bindUniformAndAttributeLocations() {
        uMvpLoc = GLES20.glGetUniformLocation(program, "uMvp")
        uModelLoc = GLES20.glGetUniformLocation(program, "uModel")
        uCamPosLoc = GLES20.glGetUniformLocation(program, "uCamPos")
        uBaseColorLoc = GLES20.glGetUniformLocation(program, "uBaseColor")
        uMetallicLoc = GLES20.glGetUniformLocation(program, "uMetallic")
        uRoughnessLoc = GLES20.glGetUniformLocation(program, "uRoughness")
        uEmissiveLoc = GLES20.glGetUniformLocation(program, "uEmissive")
        uSurfaceTypeLoc = GLES20.glGetUniformLocation(program, "uSurfaceType")
        uTexLoc = GLES20.glGetUniformLocation(program, "uTex")
        uHeadlightGlowLoc = GLES20.glGetUniformLocation(program, "uHeadlightGlow")
        uLeftIndGlowLoc = GLES20.glGetUniformLocation(program, "uLeftIndGlow")
        uRightIndGlowLoc = GLES20.glGetUniformLocation(program, "uRightIndGlow")
        uTaillightGlowLoc = GLES20.glGetUniformLocation(program, "uTaillightGlow")
        uBrakeGlowLoc = GLES20.glGetUniformLocation(program, "uBrakeGlow")
        uReverseGlowLoc = GLES20.glGetUniformLocation(program, "uReverseGlow")

        aPosLoc = GLES20.glGetAttribLocation(program, "aPos")
        aNormLoc = GLES20.glGetAttribLocation(program, "aNorm")
        aTexLoc = GLES20.glGetAttribLocation(program, "aTex")
        aColorLoc = GLES20.glGetAttribLocation(program, "aColor")
        aLampGroupLoc = GLES20.glGetAttribLocation(program, "aLampGroup")

        uFloorMvpLoc = GLES20.glGetUniformLocation(floorProgram, "uMvp")
        uFloorHeadLoc = GLES20.glGetUniformLocation(floorProgram, "uHeadlightGlow")
        uFloorLeftIndLoc = GLES20.glGetUniformLocation(floorProgram, "uLeftIndGlow")
        uFloorRightIndLoc = GLES20.glGetUniformLocation(floorProgram, "uRightIndGlow")
        uFloorBrakeLoc = GLES20.glGetUniformLocation(floorProgram, "uBrakeGlow")
        uFloorReverseLoc = GLES20.glGetUniformLocation(floorProgram, "uReverseGlow")
        aFloorPosLoc = GLES20.glGetAttribLocation(floorProgram, "aPos")
    }

    private fun uploadTextures() {
        val wIds = IntArray(1)
        GLES20.glGenTextures(1, wIds, 0)
        whiteTextureId = wIds[0]
        val whiteBmp = Bitmap.createBitmap(intArrayOf(-1), 1, 1, Bitmap.Config.ARGB_8888)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTextureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, whiteBmp, 0)
        whiteBmp.recycle()

        val count = asset.images.size
        imageTextures = IntArray(count)
        if (count == 0) return
        GLES20.glGenTextures(count, imageTextures, 0)
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        for (i in 0 until count) {
            val img = asset.images[i]
            val isPng = img.mimeType.contains("png", ignoreCase = true)
            opts.inPreferredConfig = if (isPng) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
            val decoded = BitmapFactory.decodeByteArray(img.encodedBytes, 0, img.encodedBytes.size, opts)
            if (decoded == null) {
                imageTextures[i] = whiteTextureId
                continue
            }
            // Mali-400 / OpenGL ES 2.0 requires POT textures when using GL_REPEAT & mipmaps
            val potW = nextOrNearestPot(decoded.width)
            val potH = nextOrNearestPot(decoded.height)
            val uploadBmp = if (potW != decoded.width || potH != decoded.height) {
                Bitmap.createScaledBitmap(decoded, potW, potH, true).also { decoded.recycle() }
            } else {
                decoded
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, imageTextures[i])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, uploadBmp, 0)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            uploadBmp.recycle()
        }
    }

    private fun nextOrNearestPot(v: Int): Int {
        var p = 1
        while (p < v && p < 512) p = p shl 1
        return p
    }

    private fun uploadFloorPad() {
        val yFloor = -0.82f
        val pad = floatArrayOf(
            -2.10f, yFloor, -3.55f,
            2.10f, yFloor, -3.55f,
            -2.10f, yFloor, 3.05f,
            2.10f, yFloor, 3.05f
        )
        val fb = ByteBuffer.allocateDirect(pad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(pad).position(0)
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        floorVbo = ids[0]
        allocatedBufferIds.add(floorVbo)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, floorVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, pad.size * 4, fb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun uploadStaticLightweightBatches() {
        for (b in scene.opaqueBodyBatches) {
            opaqueBodyBatches.add(uploadStaticBatch(b))
        }
        for (b in scene.blendBodyBatches) {
            blendBodyBatches.add(uploadStaticBatch(b))
        }
        for (b in scene.wheelBatches) {
            wheelBatches.add(uploadStaticBatch(b))
        }
    }

    private fun uploadStaticBatch(b: LightweightBatch): GpuBatch {
        val vboIds = IntArray(2)
        GLES20.glGenBuffers(2, vboIds, 0)
        val vbo = vboIds[0]
        val ibo = vboIds[1]
        allocatedBufferIds.add(vbo)
        allocatedBufferIds.add(ibo)

        val vBuf = ByteBuffer.allocateDirect(b.interleavedFloats.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        vBuf.put(b.interleavedFloats).position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, b.interleavedFloats.size * 4, vBuf, GLES20.GL_STATIC_DRAW)

        val iBuf = ByteBuffer.allocateDirect(b.indices.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
        iBuf.put(b.indices).position(0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, b.indices.size * 2, iBuf, GLES20.GL_STATIC_DRAW)

        return GpuBatch(b.panelGroup, b.wheelNodeIndex, b.material, b.surfaceType, vbo, ibo, b.indexCount)
    }

    fun releaseGlResources() {
        glReady = false
        if (allocatedBufferIds.isNotEmpty()) {
            val arr = allocatedBufferIds.toIntArray()
            GLES20.glDeleteBuffers(arr.size, arr, 0)
            allocatedBufferIds.clear()
        }
        if (imageTextures.isNotEmpty()) {
            val uniqueTex = imageTextures.filter { it != 0 && it != whiteTextureId }.toIntArray()
            if (uniqueTex.isNotEmpty()) {
                GLES20.glDeleteTextures(uniqueTex.size, uniqueTex, 0)
            }
            imageTextures = IntArray(0)
        }
        if (whiteTextureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(whiteTextureId), 0)
            whiteTextureId = 0
        }
        if (program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
        if (floorProgram != 0) {
            GLES20.glDeleteProgram(floorProgram)
            floorProgram = 0
        }
        opaqueBodyBatches.clear()
        blendBodyBatches.clear()
        wheelBatches.clear()
        floorVbo = 0
    }

    private fun buildProgram(vsSource: String, fsSource: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSource)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSource)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val err = GLES20.glGetProgramInfoLog(prog)
            GLES20.glDeleteProgram(prog)
            throw IllegalStateException("Shader link error: $err")
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val err = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("Shader compile error: $err")
        }
        return shader
    }

    companion object {
        private const val CAR_VERTEX_SHADER = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPos;
            attribute vec3 aNorm;
            attribute vec2 aTex;
            attribute vec4 aColor;
            attribute float aLampGroup;
            varying vec3 vWorldPos;
            varying vec3 vWorldNorm;
            varying vec2 vTex;
            varying vec4 vColor;
            varying float vLampGroup;
            void main() {
                vec4 worldPos = uModel * vec4(aPos, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNorm = normalize((uModel * vec4(aNorm, 0.0)).xyz);
                vTex = aTex;
                vColor = aColor;
                vLampGroup = aLampGroup;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val CAR_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec3 uCamPos;
            uniform vec4 uBaseColor;
            uniform float uMetallic;
            uniform float uRoughness;
            uniform vec3 uEmissive;
            uniform float uSurfaceType;
            uniform float uHeadlightGlow;
            uniform float uLeftIndGlow;
            uniform float uRightIndGlow;
            uniform float uTaillightGlow;
            uniform float uBrakeGlow;
            uniform float uReverseGlow;
            varying vec3 vWorldPos;
            varying vec3 vWorldNorm;
            varying vec2 vTex;
            varying vec4 vColor;
            varying float vLampGroup;

            vec3 studioEnv(vec3 r) {
                float up = clamp(r.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 ground = vec3(0.10, 0.14, 0.20);
                vec3 horizon = vec3(0.84, 0.90, 0.98);
                vec3 sky = vec3(0.45, 0.62, 0.85);
                vec3 env = mix(ground, sky, smoothstep(0.32, 0.88, up));
                float band = exp(-abs(r.y - 0.06) * 14.0);
                float softbox = smoothstep(0.55, 0.92, r.y) * smoothstep(-0.6, 0.4, -r.z);
                return env + horizon * band * 0.62 + vec3(1.0, 0.99, 0.96) * softbox * 0.55;
            }

            void main() {
                vec3 N = normalize(vWorldNorm);
                if (!gl_FrontFacing) N = -N;
                vec3 V = normalize(uCamPos - vWorldPos);
                vec3 R = reflect(-V, N);
                float ndotv = clamp(dot(N, V), 0.0, 1.0);
                float fresnel = pow(1.0 - ndotv, 3.2);

                vec3 L1 = normalize(vec3(-0.55, 0.85, -0.45));
                vec3 L2 = normalize(vec3(0.65, 0.55, 0.68));
                vec3 H1 = normalize(L1 + V);
                vec3 H2 = normalize(L2 + V);

                // 1. Window & Windscreen Glossy Automotive Smoked Crystal Glass
                if (uSurfaceType > 0.5 && uSurfaceType < 1.5) {
                    vec3 env = studioEnv(R);
                    float glassSpec = pow(max(dot(N, H1), 0.0), 115.0) + pow(max(dot(N, H2), 0.0), 76.0) * 0.62;
                    float gFresnel = 0.16 + 0.84 * fresnel;
                    vec3 tint = clamp(uBaseColor.rgb * 1.4, vec3(0.03), vec3(0.18));
                    vec3 col = mix(tint, env, clamp(gFresnel * 0.90 + 0.16, 0.0, 1.0)) + vec3(1.0, 0.99, 0.97) * glassSpec * 0.95;
                    float alpha = clamp(max(uBaseColor.a, 0.50) * 0.82 + gFresnel * 0.36 + glassSpec * 0.32, 0.48, 0.95);
                    gl_FragColor = vec4(clamp(col, 0.0, 1.0), alpha);
                    return;
                }

                // Compute calibrated optical glow factor for active vehicle lamps
                vec3 glowCol = vec3(0.0);
                float glowVal = 0.0;
                if (vLampGroup > 0.5 && vLampGroup < 1.5) {
                    glowCol = vec3(0.90, 0.96, 1.0);
                    glowVal = uHeadlightGlow;
                } else if (vLampGroup > 1.5 && vLampGroup < 2.5) {
                    glowCol = vec3(1.0, 0.54, 0.02);
                    glowVal = uLeftIndGlow;
                } else if (vLampGroup > 2.5 && vLampGroup < 3.5) {
                    glowCol = vec3(1.0, 0.54, 0.02);
                    glowVal = uRightIndGlow;
                } else if (vLampGroup > 3.5 && vLampGroup < 4.5) {
                    glowCol = vec3(1.0, 0.10, 0.06);
                    glowVal = uTaillightGlow;
                } else if (vLampGroup > 4.5 && vLampGroup < 5.5) {
                    glowCol = vec3(1.0, 0.08, 0.05);
                    glowVal = uBrakeGlow;
                } else if (vLampGroup > 5.5 && vLampGroup < 6.5) {
                    glowCol = vec3(0.96, 0.98, 1.0);
                    glowVal = uReverseGlow;
                }

                // 2. Clear & Smoked Lamp Outer Lenses (stays glassy & crystal clear even when lit)
                if (uSurfaceType > 1.5 && uSurfaceType < 2.5) {
                    vec3 env = studioEnv(R);
                    float lensSpec = pow(max(dot(N, H1), 0.0), 120.0) + pow(max(dot(N, H2), 0.0), 80.0) * 0.65;
                    float core = 0.40 + 0.60 * ndotv;
                    vec3 baseTint = mix(vec3(0.24, 0.30, 0.36), uBaseColor.rgb * 0.45, 0.65);
                    vec3 lensCol = mix(baseTint, env, 0.38 + 0.55 * fresnel)
                        + vec3(1.0) * lensSpec * 0.95
                        + glowCol * glowVal * core * 0.76;
                    float lensAlpha = clamp(0.34 + fresnel * 0.38 + lensSpec * 0.35 + glowVal * 0.34, 0.32, 0.90);
                    gl_FragColor = vec4(clamp(lensCol, 0.0, 1.0), lensAlpha);
                    return;
                }

                // 3. Jewel Turn Signals (front, rear & fender side repeaters) & Ruby Taillights
                vec4 texCol = texture2D(uTex, vTex);
                vec4 albedo = texCol * uBaseColor * vColor;
                if (uSurfaceType > 2.5) {
                    float jewelSpec = pow(max(dot(N, H1), 0.0), 92.0) + pow(max(dot(N, H2), 0.0), 58.0) * 0.58;
                    vec3 jewelCol = albedo.rgb * (0.58 + 0.56 * max(dot(N, L1), 0.0))
                        + studioEnv(R) * (0.14 + 0.34 * fresnel)
                        + vec3(1.0) * jewelSpec * 0.78
                        + glowCol * glowVal * (0.62 + 0.38 * ndotv);
                    gl_FragColor = vec4(clamp(jewelCol, 0.0, 1.0), 1.0);
                    return;
                }

                // 4. Standard PBR Showroom Surfaces (Pearl White, Gloss Black Roof, Matte Grille, Machined Silver Alloy, Tyres, Seats)
                float hemi = clamp(N.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 ambientCol = mix(vec3(0.40, 0.44, 0.50), vec3(0.92, 0.95, 0.99), hemi);
                float ndl1 = max(dot(N, L1), 0.0);
                float ndl2 = max(dot(N, L2), 0.0) * 0.56;
                float diffuseWeight = mix(1.0, 0.38, uMetallic);
                vec3 diffuse = albedo.rgb * diffuseWeight * (ambientCol * 0.64 + vec3(1.0, 0.99, 0.97) * ndl1 * 0.62 + vec3(0.84, 0.90, 1.0) * ndl2);

                float smoothness = clamp(1.0 - uRoughness, 0.0, 1.0);
                float gloss = mix(10.0, 96.0, smoothness);
                float specPow = pow(max(dot(N, H1), 0.0), gloss);
                vec3 f0Tint = mix(vec3(0.30), albedo.rgb, uMetallic);
                vec3 specCol = f0Tint * specPow * (0.32 + 0.68 * smoothness) * mix(1.0, 1.45, uMetallic);
                vec3 clearcoat = studioEnv(R) * mix(vec3(1.0), albedo.rgb, uMetallic * 0.85) * (0.07 + 0.28 * fresnel) * smoothness * mix(0.75, 1.05, uMetallic);

                vec3 finalRgb = diffuse + specCol + clearcoat + uEmissive + glowCol * glowVal * 0.78;
                gl_FragColor = vec4(clamp(finalRgb, 0.0, 1.0), albedo.a);
            }
        """

        private const val FLOOR_VERTEX_SHADER = """
            uniform mat4 uMvp;
            attribute vec3 aPos;
            varying vec2 vXz;
            void main() {
                vXz = aPos.xz;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FLOOR_FRAGMENT_SHADER = """
            precision mediump float;
            uniform float uHeadlightGlow;
            uniform float uLeftIndGlow;
            uniform float uRightIndGlow;
            uniform float uBrakeGlow;
            uniform float uReverseGlow;
            varying vec2 vXz;

            float softSpot(vec2 p, vec2 center, vec2 radii) {
                vec2 q = (p - center) / radii;
                float r2 = dot(q, q);
                float f = clamp(1.0 - r2, 0.0, 1.0);
                return f * f;
            }

            void main() {
                vec2 d = vec2(vXz.x / 1.55, (vXz.y + 0.05) / 2.45);
                float r2 = dot(d, d);
                float baseAlpha = clamp(1.0 - r2, 0.0, 1.0);
                baseAlpha = baseAlpha * baseAlpha * 0.65;
                vec3 floorCol = mix(vec3(0.06, 0.13, 0.22), vec3(0.01, 0.02, 0.04), clamp(r2 * 1.4, 0.0, 1.0));
                float outAlpha = baseAlpha;

                // Subtle ground light cones ahead of front bumper (z < -2.0)
                if (uHeadlightGlow > 0.02) {
                    float lenZ = mix(0.35, 1.15, clamp(uHeadlightGlow / 1.35, 0.0, 1.0));
                    float spreadX = mix(0.28, 0.56, clamp(uHeadlightGlow / 1.35, 0.0, 1.0));
                    float beamL = softSpot(vXz, vec2(-0.62, -2.08 - lenZ * 0.45), vec2(spreadX, lenZ));
                    float beamR = softSpot(vXz, vec2(0.62, -2.08 - lenZ * 0.45), vec2(spreadX, lenZ));
                    float b = (beamL + beamR) * clamp(uHeadlightGlow * 0.28, 0.0, 0.36);
                    floorCol += vec3(0.76, 0.89, 1.0) * b;
                    outAlpha = max(outAlpha, b * 0.85);
                }

                // Soft rear brake & reverse floor reflections (z > +1.9)
                if (uBrakeGlow > 0.02) {
                    float brkL = softSpot(vXz, vec2(-0.68, 2.18), vec2(0.42, 0.50));
                    float brkR = softSpot(vXz, vec2(0.68, 2.18), vec2(0.42, 0.50));
                    float br = (brkL + brkR) * clamp(uBrakeGlow * 0.24, 0.0, 0.32);
                    floorCol += vec3(1.0, 0.14, 0.10) * br;
                    outAlpha = max(outAlpha, br * 0.85);
                }
                if (uReverseGlow > 0.02) {
                    float revL = softSpot(vXz, vec2(-0.48, 2.28), vec2(0.35, 0.55));
                    float revR = softSpot(vXz, vec2(0.48, 2.28), vec2(0.35, 0.55));
                    float rv = (revL + revR) * clamp(uReverseGlow * 0.25, 0.0, 0.32);
                    floorCol += vec3(0.95, 0.97, 1.0) * rv;
                    outAlpha = max(outAlpha, rv * 0.85);
                }

                // Side indicator floor accents
                if (uLeftIndGlow > 0.02) {
                    float indLF = softSpot(vXz, vec2(-0.98, -1.85), vec2(0.36, 0.42));
                    float indLR = softSpot(vXz, vec2(-0.98, 1.85), vec2(0.36, 0.42));
                    float il = (indLF + indLR) * uLeftIndGlow * 0.24;
                    floorCol += vec3(1.0, 0.58, 0.06) * il;
                    outAlpha = max(outAlpha, il * 0.8);
                }
                if (uRightIndGlow > 0.02) {
                    float indRF = softSpot(vXz, vec2(0.98, -1.85), vec2(0.36, 0.42));
                    float indRR = softSpot(vXz, vec2(0.98, 1.85), vec2(0.36, 0.42));
                    float ir = (indRF + indRR) * uRightIndGlow * 0.24;
                    floorCol += vec3(1.0, 0.58, 0.06) * ir;
                    outAlpha = max(outAlpha, ir * 0.8);
                }

                gl_FragColor = vec4(clamp(floorCol, 0.0, 1.0), clamp(outAlpha, 0.0, 0.95));
            }
        """
    }
}
