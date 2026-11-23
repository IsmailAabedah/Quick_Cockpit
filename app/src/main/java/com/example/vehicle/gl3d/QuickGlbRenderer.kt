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
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SafeMsaaOrStandardEglConfigChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val msaaSpec = intArrayOf(
            EGL10.EGL_RED_SIZE, 8,
            EGL10.EGL_GREEN_SIZE, 8,
            EGL10.EGL_BLUE_SIZE, 8,
            EGL10.EGL_ALPHA_SIZE, 8,
            EGL10.EGL_DEPTH_SIZE, 16,
            EGL10.EGL_RENDERABLE_TYPE, 4, // EGL_OPENGL_ES2_BIT
            EGL10.EGL_SAMPLE_BUFFERS, 1,
            EGL10.EGL_SAMPLES, 4,
            EGL10.EGL_NONE
        )
        val count = IntArray(1)
        val configs = arrayOfNulls<EGLConfig>(16)
        if (egl.eglChooseConfig(display, msaaSpec, configs, configs.size, count) && count[0] > 0) {
            configs[0]?.let { return it }
        }

        val standardSpec = intArrayOf(
            EGL10.EGL_RED_SIZE, 8,
            EGL10.EGL_GREEN_SIZE, 8,
            EGL10.EGL_BLUE_SIZE, 8,
            EGL10.EGL_ALPHA_SIZE, 8,
            EGL10.EGL_DEPTH_SIZE, 16,
            EGL10.EGL_RENDERABLE_TYPE, 4,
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
    private val asset: GlbVehicleAsset,
    private val diagnostics: DiagnosticCenter?,
    private val onGlError: (String) -> Unit
) : GLSurfaceView.Renderer {

    private class GpuPrimitiveBuffers(
        val primitive: GlbPrimitive,
        val material: GlbMaterial,
        val vertexVbo: Int,
        val indexVbo: Int,
        val indexCount: Int,
        val stagingFloats: FloatArray,
        val stagingBuffer: FloatBuffer
    )

    private val evaluator = GlbSkinAndAnimationEvaluator(asset)

    @Volatile var targetPose: VehiclePanelPose = VehiclePanelPose()
    @Volatile var targetLights: VehicleLightingUniforms = VehicleLightingUniforms()
    @Volatile var speedKmh: Int = 0
    @Volatile var isReverse: Boolean = false
    @Volatile var animationsEnabled: Boolean = true
    @Volatile var cameraYawDeg: Float = -34f
    @Volatile var cameraPitchDeg: Float = 16f
    @Volatile var cameraDistance: Float = 4.55f

    private var wheelAngleRad: Float = 0f
    private var lastWheelFrameNs: Long = 0L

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
    private var aFloorPosLoc = -1

    private var whiteTextureId = 0
    private var imageTextures: IntArray = IntArray(0)
    private val opaqueBodyPrims = ArrayList<GpuPrimitiveBuffers>()
    private val blendBodyPrims = ArrayList<GpuPrimitiveBuffers>()
    private val wheelPrims = ArrayList<GpuPrimitiveBuffers>()

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val skinnedMeshMatrix = FloatArray(16)

    private val cameraPos = FloatArray(3)
    private val lightUniformsBuf = VehicleLightingUniforms()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        try {
            glReady = false
            releaseBuffersOnly()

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
            allocateMeshBuffers()

            // Force initial skinning calculation & VBO upload
            evaluator.evaluate(targetPose)
            uploadSkinnedPrimitivesToGpu()
            evaluator.markClean()
            glReady = true
        } catch (t: Throwable) {
            glReady = false
            val msg = t.message ?: t.javaClass.simpleName
            GlGpuCapabilityProbe.reportFallback(msg, diagnostics)
            onGlError(msg)
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, safeW, safeH)
        val aspect = safeW.toFloat() / safeH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 34f, aspect, 0.2f, 40f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (!glReady) return
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val nowNs = System.nanoTime()
        val spd = speedKmh
        if (animationsEnabled && spd > 0) {
            if (lastWheelFrameNs != 0L) {
                val dt = (nowNs - lastWheelFrameNs) / 1_000_000_000f
                wheelAngleRad = WheelKinematics.advanceWheelAngleRad(wheelAngleRad, spd, isReverse, dt)
            }
            lastWheelFrameNs = nowNs
        } else {
            lastWheelFrameNs = 0L
        }

        // 1. Evaluate animation clips + bone hierarchy + skinning (skips heavy work if panels steady)
        evaluator.evaluate(targetPose.copy(wheelSpinAngleRad = wheelAngleRad))
        if (evaluator.panelsDirty) {
            uploadSkinnedPrimitivesToGpu()
            evaluator.markClean()
        }

        // 2. Orbit camera lookAt around vehicle center (0, -0.04, -0.05)
        val yawRad = (cameraYawDeg * PI / 180.0).toFloat()
        val pitchRad = (cameraPitchDeg.coerceIn(5f, 58f) * PI / 180.0).toFloat()
        val targetX = 0f
        val targetY = -0.04f
        val targetZ = -0.05f
        val cosP = cos(pitchRad)
        val eyeX = targetX + cameraDistance * cosP * sin(yawRad)
        val eyeY = targetY + cameraDistance * sin(pitchRad)
        val eyeZ = targetZ - cameraDistance * cosP * cos(yawRad)
        cameraPos[0] = eyeX; cameraPos[1] = eyeY; cameraPos[2] = eyeZ

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, targetX, targetY, targetZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // 3. Draw soft turntable floor halo at wheel ground height (y = -0.82)
        drawStudioFloorPad()

        // 4. Bind main car shader & global camera/lamp uniforms
        GLES20.glUseProgram(program)
        GLES20.glUniform3f(uCamPosLoc, cameraPos[0], cameraPos[1], cameraPos[2])
        val lights = targetLights
        GLES20.glUniform1f(uHeadlightGlowLoc, lights.headlightGlow)
        GLES20.glUniform1f(uLeftIndGlowLoc, lights.leftIndicatorGlow)
        GLES20.glUniform1f(uRightIndGlowLoc, lights.rightIndicatorGlow)
        GLES20.glUniform1f(uTaillightGlowLoc, lights.taillightGlow)
        GLES20.glUniform1f(uBrakeGlowLoc, lights.brakeGlow)
        GLES20.glUniform1f(uReverseGlowLoc, lights.reverseGlow)

        // 5. Draw opaque primitives of Mesh 0 (car body, roof, doors, interior, lamps)
        val skinnedNode = asset.skinnedMeshNodeIndex.coerceAtLeast(0)
        evaluator.getWorldMatrixCopy(skinnedNode, skinnedMeshMatrix)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, skinnedMeshMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelLoc, 1, false, skinnedMeshMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)

        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        for (i in 0 until opaqueBodyPrims.size) {
            drawPrimitive(opaqueBodyPrims[i])
        }

        // 6. Draw 4 unskinned Mesh 1 wheel instances using live wheel node world matrices
        val wheels = asset.wheelInstanceNodes
        for (wi in 0 until wheels.size) {
            evaluator.getWorldMatrixCopy(wheels[wi], modelMatrix)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
            for (pi in 0 until wheelPrims.size) {
                drawPrimitive(wheelPrims[pi])
            }
        }

        // 7. Draw translucent glass & lamp lens primitives last
        GLES20.glUniformMatrix4fv(uModelLoc, 1, false, skinnedMeshMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, skinnedMeshMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        for (i in 0 until blendBodyPrims.size) {
            drawPrimitive(blendBodyPrims[i])
        }
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawStudioFloorPad() {
        GLES20.glUseProgram(floorProgram)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        GLES20.glUniformMatrix4fv(uFloorMvpLoc, 1, false, vpMatrix, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, floorVbo)
        GLES20.glEnableVertexAttribArray(aFloorPosLoc)
        GLES20.glVertexAttribPointer(aFloorPosLoc, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aFloorPosLoc)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawPrimitive(buf: GpuPrimitiveBuffers) {
        val mat = buf.material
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

        val texId = if (mat.baseColorImageIndex in imageTextures.indices) {
            imageTextures[mat.baseColorImageIndex]
        } else {
            whiteTextureId
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(uTexLoc, 0)

        val strideBytes = GlbSkinAndAnimationEvaluator.FLOATS_PER_VERTEX * 4
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buf.vertexVbo)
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

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, buf.indexVbo)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, buf.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private fun bindUniformAndAttributeLocations() {
        uMvpLoc = GLES20.glGetUniformLocation(program, "uMvp")
        uModelLoc = GLES20.glGetUniformLocation(program, "uModel")
        uCamPosLoc = GLES20.glGetUniformLocation(program, "uCamPos")
        uBaseColorLoc = GLES20.glGetUniformLocation(program, "uBaseColor")
        uMetallicLoc = GLES20.glGetUniformLocation(program, "uMetallic")
        uRoughnessLoc = GLES20.glGetUniformLocation(program, "uRoughness")
        uEmissiveLoc = GLES20.glGetUniformLocation(program, "uEmissive")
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
        aFloorPosLoc = GLES20.glGetAttribLocation(floorProgram, "aPos")
    }

    private fun uploadTextures() {
        // 1x1 white fallback texture for untextured materials (Roof_Black_Glossy, Glass, WheelDetail, etc.)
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
        for (i in 0 until count) {
            val bytes = asset.images[i].encodedBytes
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (decoded == null) {
                imageTextures[i] = whiteTextureId
                continue
            }
            // Mali-400 / strict OpenGL ES 2.0 requires POT textures for GL_REPEAT & mipmapping!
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
        while (p < v && p < 1024) p = p shl 1
        return p
    }

    private fun uploadFloorPad() {
        val yFloor = -0.82f
        val pad = floatArrayOf(
            -1.95f, yFloor, -2.65f,
            1.95f, yFloor, -2.65f,
            -1.95f, yFloor, 2.55f,
            1.95f, yFloor, 2.55f
        )
        val fb = ByteBuffer.allocateDirect(pad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fb.put(pad).position(0)
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        floorVbo = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, floorVbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, pad.size * 4, fb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun allocateMeshBuffers() {
        val defaultMat = GlbMaterial(0, "default", GlbAlphaMode.OPAQUE, 0.5f, false, floatArrayOf(1f, 1f, 1f, 1f), -1, 0f, 0.5f, floatArrayOf(0f, 0f, 0f))

        // Mesh 0: Skinned body + doors + glass + lamps
        val bodyMesh = asset.meshes.getOrNull(0)
        if (bodyMesh != null) {
            for (prim in bodyMesh.primitives) {
                val mat = asset.materials.getOrNull(prim.materialIndex) ?: defaultMat
                val buf = createGpuPrimitive(prim, mat, dynamicVertex = true)
                if (mat.alphaMode == GlbAlphaMode.BLEND) {
                    blendBodyPrims.add(buf)
                } else {
                    opaqueBodyPrims.add(buf)
                }
            }
        }

        // Mesh 1: Unskinned shared wheel geometry rendered 4 times
        val wheelMesh = asset.meshes.getOrNull(1)
        if (wheelMesh != null) {
            for (prim in wheelMesh.primitives) {
                val mat = asset.materials.getOrNull(prim.materialIndex) ?: defaultMat
                val buf = createGpuPrimitive(prim, mat, dynamicVertex = false)
                evaluator.writeUnskinnedPrimitiveVertices(prim, buf.stagingFloats)
                buf.stagingBuffer.position(0)
                buf.stagingBuffer.put(buf.stagingFloats)
                buf.stagingBuffer.position(0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buf.vertexVbo)
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, buf.stagingFloats.size * 4, buf.stagingBuffer, GLES20.GL_STATIC_DRAW)
                wheelPrims.add(buf)
            }
        }
    }

    private fun createGpuPrimitive(
        prim: GlbPrimitive,
        mat: GlbMaterial,
        dynamicVertex: Boolean
    ): GpuPrimitiveBuffers {
        val vboIds = IntArray(2)
        GLES20.glGenBuffers(2, vboIds, 0)
        val vbo = vboIds[0]
        val ibo = vboIds[1]

        val floatCount = prim.vertexCount * GlbSkinAndAnimationEvaluator.FLOATS_PER_VERTEX
        val staging = FloatArray(floatCount)
        val stagingBuf = ByteBuffer.allocateDirect(floatCount * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(
            GLES20.GL_ARRAY_BUFFER,
            floatCount * 4,
            null,
            if (dynamicVertex) GLES20.GL_DYNAMIC_DRAW else GLES20.GL_STATIC_DRAW
        )

        val idxBuf: ShortBuffer = ByteBuffer.allocateDirect(prim.indices.size * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
        idxBuf.put(prim.indices).position(0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, prim.indices.size * 2, idxBuf, GLES20.GL_STATIC_DRAW)

        return GpuPrimitiveBuffers(prim, mat, vbo, ibo, prim.indices.size, staging, stagingBuf)
    }

    private fun uploadSkinnedPrimitivesToGpu() {
        for (i in 0 until opaqueBodyPrims.size) {
            uploadSingleSkinned(opaqueBodyPrims[i])
        }
        for (i in 0 until blendBodyPrims.size) {
            uploadSingleSkinned(blendBodyPrims[i])
        }
    }

    private fun uploadSingleSkinned(buf: GpuPrimitiveBuffers) {
        evaluator.writeSkinnedPrimitiveVertices(buf.primitive, buf.stagingFloats)
        buf.stagingBuffer.position(0)
        buf.stagingBuffer.put(buf.stagingFloats)
        buf.stagingBuffer.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buf.vertexVbo)
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, buf.stagingFloats.size * 4, buf.stagingBuffer)
    }

    fun releaseBuffersOnly() {
        opaqueBodyPrims.clear()
        blendBodyPrims.clear()
        wheelPrims.clear()
        imageTextures = IntArray(0)
        whiteTextureId = 0
        floorVbo = 0
        program = 0
        floorProgram = 0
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

            void main() {
                vec4 texCol = texture2D(uTex, vTex);
                vec4 albedo = texCol * uBaseColor * vColor;
                vec3 N = normalize(vWorldNorm);
                if (!gl_FrontFacing) N = -N;
                vec3 V = normalize(uCamPos - vWorldPos);

                // Automotive studio hemisphere + key + cool rim lighting
                vec3 L1 = normalize(vec3(-0.55, 0.85, -0.45));
                vec3 L2 = normalize(vec3(0.65, 0.45, 0.70));
                float hemi = clamp(N.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 ambientCol = mix(vec3(0.24, 0.27, 0.32), vec3(0.72, 0.76, 0.82), hemi);

                float ndl1 = max(dot(N, L1), 0.0);
                float ndl2 = max(dot(N, L2), 0.0) * 0.48;
                vec3 diffuse = albedo.rgb * (ambientCol * 0.58 + vec3(1.0, 0.98, 0.95) * ndl1 * 0.78 + vec3(0.75, 0.86, 1.0) * ndl2);

                // Clearcoat & metallic studio reflection highlight
                vec3 H1 = normalize(L1 + V);
                float gloss = mix(10.0, 96.0, clamp(1.0 - uRoughness, 0.0, 1.0));
                float specPow = pow(max(dot(N, H1), 0.0), gloss);
                float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
                vec3 specCol = mix(vec3(0.22), vec3(0.92), uMetallic) * specPow * (0.45 + 0.65 * (1.0 - uRoughness));
                vec3 rim = vec3(0.32, 0.48, 0.68) * fresnel * (0.18 + 0.42 * (1.0 - uRoughness));

                // Live vehicle lamp emission driven strictly by VehicleState.lights
                vec3 lampEmit = uEmissive;
                if (vLampGroup > 0.5 && vLampGroup < 1.5) {
                    lampEmit += vec3(0.86, 0.94, 1.0) * uHeadlightGlow;
                } else if (vLampGroup > 1.5 && vLampGroup < 2.5) {
                    lampEmit += vec3(1.0, 0.56, 0.06) * uLeftIndGlow;
                } else if (vLampGroup > 2.5 && vLampGroup < 3.5) {
                    lampEmit += vec3(1.0, 0.56, 0.06) * uRightIndGlow;
                } else if (vLampGroup > 3.5 && vLampGroup < 4.5) {
                    lampEmit += vec3(1.0, 0.10, 0.06) * uTaillightGlow;
                } else if (vLampGroup > 4.5 && vLampGroup < 5.5) {
                    lampEmit += vec3(1.0, 0.08, 0.05) * uBrakeGlow;
                } else if (vLampGroup > 5.5 && vLampGroup < 6.5) {
                    lampEmit += vec3(0.98, 0.99, 1.0) * uReverseGlow;
                }

                vec3 finalRgb = diffuse + specCol + rim + lampEmit;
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
            varying vec2 vXz;
            void main() {
                vec2 d = vec2(vXz.x / 1.45, (vXz.y + 0.05) / 2.35);
                float r2 = dot(d, d);
                float alpha = clamp(1.0 - r2, 0.0, 1.0);
                alpha = alpha * alpha * 0.68;
                vec3 floorCol = mix(vec3(0.06, 0.14, 0.24), vec3(0.01, 0.02, 0.04), clamp(r2 * 1.4, 0.0, 1.0));
                gl_FragColor = vec4(floorCol, alpha);
            }
        """
    }
}
