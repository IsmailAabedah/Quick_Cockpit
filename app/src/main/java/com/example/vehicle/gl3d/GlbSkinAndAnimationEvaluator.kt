package com.example.vehicle.gl3d

import com.example.model.DoorOpenState
import com.example.model.VehicleState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class VehiclePanelPose(
    val frontLeftDoorFrac: Float = 0f,
    val frontRightDoorFrac: Float = 0f,
    val rearLeftDoorFrac: Float = 0f,
    val rearRightDoorFrac: Float = 0f,
    val hoodPreviewFrac: Float = 0f, // Strictly manual preview (VehicleState has no CAN hood signal)
    val trunkFrac: Float = 0f,
    val wheelSpinAngleRad: Float = 0f
) {
    fun panelSignatureMatches(other: VehiclePanelPose?): Boolean {
        if (other == null) return false
        val eps = 0.0005f
        return abs(frontLeftDoorFrac - other.frontLeftDoorFrac) < eps &&
            abs(frontRightDoorFrac - other.frontRightDoorFrac) < eps &&
            abs(rearLeftDoorFrac - other.rearLeftDoorFrac) < eps &&
            abs(rearRightDoorFrac - other.rearRightDoorFrac) < eps &&
            abs(hoodPreviewFrac - other.hoodPreviewFrac) < eps &&
            abs(trunkFrac - other.trunkFrac) < eps
    }

    companion object {
        fun targetPanelPoseFromState(
            vehicleState: VehicleState,
            hoodPreviewOpen: Boolean,
            wheelSpinAngleRad: Float
        ): VehiclePanelPose = VehiclePanelPose(
            frontLeftDoorFrac = if (vehicleState.doors.frontLeft == DoorOpenState.OPEN) 1f else 0f,
            frontRightDoorFrac = if (vehicleState.doors.frontRight == DoorOpenState.OPEN) 1f else 0f,
            rearLeftDoorFrac = if (vehicleState.doors.rearLeft == DoorOpenState.OPEN) 1f else 0f,
            rearRightDoorFrac = if (vehicleState.doors.rearRight == DoorOpenState.OPEN) 1f else 0f,
            hoodPreviewFrac = if (hoodPreviewOpen) 1f else 0f,
            trunkFrac = if (vehicleState.doors.trunk == DoorOpenState.OPEN) 1f else 0f,
            wheelSpinAngleRad = wheelSpinAngleRad
        )
    }
}

data class VehicleLightingUniforms(
    val headlightGlow: Float = 0f,      // 0..1.35 (DRL/position/low/high beam)
    val leftIndicatorGlow: Float = 0f,  // 0..1.0
    val rightIndicatorGlow: Float = 0f, // 0..1.0
    val taillightGlow: Float = 0f,      // 0..1.25 (position or brake)
    val brakeGlow: Float = 0f,          // 0..1.35 (brake pedal / brakeLamp)
    val reverseGlow: Float = 0f         // 0..1.25 (reverse gear / reverseLamp)
) {
    companion object {
        fun fromVehicleState(
            vehicleState: VehicleState,
            blinkWave01: Float
        ): VehicleLightingUniforms {
            val l = vehicleState.lights
            val headlightGlow = when {
                l.highBeam -> 1.35f
                l.lowBeam -> 0.90f
                l.drl || l.positionLamp -> 0.36f
                else -> 0f
            }
            val leftOn = l.leftIndicatorActive || l.hazardActive
            val rightOn = l.rightIndicatorActive || l.hazardActive
            val pulse = blinkWave01.coerceIn(0f, 1f)
            val brakeActive = l.brakeLamp || vehicleState.brakePedalPressed.value == true
            val reverseActive = l.reverseLamp || vehicleState.isInReverse
            val tailGlow = when {
                brakeActive -> 1.25f
                l.positionLamp || l.rearFog -> 0.60f
                else -> 0f
            }
            return VehicleLightingUniforms(
                headlightGlow = headlightGlow,
                leftIndicatorGlow = if (leftOn) pulse else 0f,
                rightIndicatorGlow = if (rightOn) pulse else 0f,
                taillightGlow = tailGlow,
                brakeGlow = if (brakeActive) 1.35f else 0f,
                reverseGlow = if (reverseActive) 1.25f else 0f
            )
        }
    }
}

object WheelKinematics {
    private const val WHEEL_RADIUS_M = 0.34f // Saipa Quick 185/65R14 / 195/55R15 ~0.31-0.34m matching Mesh 1 bounds

    /**
     * Advances wheel rotation angle in radians from real vehicle speed (km/h).
     * Because Node 0 rotates local Blender space -90° around +X (+Y=forward, +Z=up),
     * forward motion corresponds to NEGATIVE rotation around local +X axle
     * so top of tire (+Z) moves forward (+Y), while reverse rotates positively.
     */
    fun advanceWheelAngleRad(
        currentAngleRad: Float,
        speedKmh: Int?,
        isReverse: Boolean,
        deltaSec: Float
    ): Float {
        val vKmh = speedKmh ?: 0
        if (vKmh <= 0 || deltaSec <= 0f) return currentAngleRad
        val clampedDt = deltaSec.coerceAtMost(0.1f)
        val metersPerSec = vKmh / 3.6f
        val omega = metersPerSec / WHEEL_RADIUS_M
        val sign = if (isReverse) 1f else -1f
        val next = currentAngleRad + sign * omega * clampedDt
        val twoPi = (2.0 * PI).toFloat()
        return ((next % twoPi) + twoPi) % twoPi
    }
}

/**
 * Evaluates GLTF hierarchical TRS matrices, 8 embedded animation clips,
 * and 58-joint Linear Blend Skinning without altering JOINTS_0 or WEIGHTS_0.
 */
class GlbSkinAndAnimationEvaluator(val asset: GlbVehicleAsset) {

    companion object {
        const val FLOATS_PER_VERTEX = 13 // px,py,pz, nx,ny,nz, u,v, r,g,b,a, lampId
        const val CLIP_FL_DOOR = "door_dside_f_open"
        const val CLIP_FR_DOOR = "door_pside_f_open"
        const val CLIP_RL_DOOR = "door_dside_r_open"
        const val CLIP_RR_DOOR = "door_pside_r_open"
        const val CLIP_HOOD = "bonnet_open"
        const val CLIP_TRUNK = "boot_open"
    }

    private val nodeCount = asset.nodes.size
    private val jointCount = asset.skinJoints.size

    private val localTranslations = FloatArray(nodeCount * 3)
    private val localRotations = FloatArray(nodeCount * 4)
    private val localScales = FloatArray(nodeCount * 3)

    private val localMatrices = FloatArray(nodeCount * 16)
    val worldMatrices = FloatArray(nodeCount * 16)
    private val restWorldMatrices = FloatArray(nodeCount * 16)
    private val panelRootNodes = IntArray(RigidPanelGroup.entries.size) { idx ->
        val name = RigidPanelGroup.entries[idx].rootNodeName
        if (name == null) -1 else asset.nodeIndexByName[name] ?: -1
    }
    private val invRestPanelMatrices = FloatArray(RigidPanelGroup.entries.size * 16)
    private val rigidPanelModelMatrices = FloatArray(RigidPanelGroup.entries.size * 16)

    private val invMeshWorld = FloatArray(16)
    private val tempMat = FloatArray(16)
    private val tempQuat = FloatArray(4)
    private val tempVec3 = FloatArray(3)
    val jointSkinMatrices = FloatArray(jointCount * 16)

    private var lastPoseEvaluated: VehiclePanelPose? = null
    private var lastPanelEvaluated: VehiclePanelPose? = null
    private var restInitialized: Boolean = false
    var panelsDirty: Boolean = true
        private set

    init {
        evaluate(VehiclePanelPose())
        System.arraycopy(worldMatrices, 0, restWorldMatrices, 0, worldMatrices.size)
        for (gi in RigidPanelGroup.entries.indices) {
            val rootNode = panelRootNodes[gi]
            if (rootNode in 0 until nodeCount) {
                invertRigidOrAffineMat4(invMeshWorld, restWorldMatrices, rootNode * 16)
                System.arraycopy(invMeshWorld, 0, invRestPanelMatrices, gi * 16, 16)
            }
        }
        restInitialized = true
        updateRigidPanelMatrices()
    }

    fun markClean() {
        panelsDirty = false
    }

    fun getRigidPanelMatrixCopy(group: RigidPanelGroup, out16: FloatArray) {
        System.arraycopy(rigidPanelModelMatrices, group.ordinal * 16, out16, 0, 16)
    }

    private fun updateRigidPanelMatrices() {
        val skinnedNode = asset.skinnedMeshNodeIndex.coerceAtLeast(0)
        for (gi in RigidPanelGroup.entries.indices) {
            val outOff = gi * 16
            val rootNode = panelRootNodes[gi]
            if (rootNode < 0) {
                System.arraycopy(worldMatrices, skinnedNode * 16, rigidPanelModelMatrices, outOff, 16)
            } else {
                // tempMat = world[panelRoot] * inv(worldRest[panelRoot])
                mulMat4(
                    out = tempMat, outOffset = 0,
                    a = worldMatrices, aOffset = rootNode * 16,
                    b = invRestPanelMatrices, bOffset = outOff
                )
                // rigidPanelModelMatrix = tempMat * world[skinnedMeshNode]
                mulMat4(
                    out = rigidPanelModelMatrices, outOffset = outOff,
                    a = tempMat, aOffset = 0,
                    b = worldMatrices, bOffset = skinnedNode * 16
                )
            }
        }
    }

    fun evaluate(pose: VehiclePanelPose) {
        val prev = lastPoseEvaluated
        if (prev != null && prev == pose) return

        val panelsChanged = !pose.panelSignatureMatches(lastPanelEvaluated)
        if (panelsChanged) {
            panelsDirty = true
            lastPanelEvaluated = pose
        }
        lastPoseEvaluated = pose

        // 1. Reset every node to its GLTF rest TRS
        for (i in 0 until nodeCount) {
            val n = asset.nodes[i]
            val tBase = i * 3
            localTranslations[tBase] = n.restTranslation[0]
            localTranslations[tBase + 1] = n.restTranslation[1]
            localTranslations[tBase + 2] = n.restTranslation[2]

            val rBase = i * 4
            localRotations[rBase] = n.restRotation[0]
            localRotations[rBase + 1] = n.restRotation[1]
            localRotations[rBase + 2] = n.restRotation[2]
            localRotations[rBase + 3] = n.restRotation[3]

            localScales[tBase] = n.restScale[0]
            localScales[tBase + 1] = n.restScale[1]
            localScales[tBase + 2] = n.restScale[2]
        }

        // 2. Evaluate exact GLTF clips for the 4 doors, hood preview, and trunk
        applyClipNormalized(CLIP_FL_DOOR, pose.frontLeftDoorFrac.coerceIn(0f, 1f))
        applyClipNormalized(CLIP_FR_DOOR, pose.frontRightDoorFrac.coerceIn(0f, 1f))
        applyClipNormalized(CLIP_RL_DOOR, pose.rearLeftDoorFrac.coerceIn(0f, 1f))
        applyClipNormalized(CLIP_RR_DOOR, pose.rearRightDoorFrac.coerceIn(0f, 1f))
        applyClipNormalized(CLIP_HOOD, pose.hoodPreviewFrac.coerceIn(0f, 1f))
        applyClipNormalized(CLIP_TRUNK, pose.trunkFrac.coerceIn(0f, 1f))

        // 3. Apply continuous wheel spin rotation around local +X to wheel mesh instances
        if (pose.wheelSpinAngleRad != 0f) {
            val half = pose.wheelSpinAngleRad * 0.5f
            val sx = sin(half)
            val cw = cos(half)
            for (nodeIdx in asset.wheelInstanceNodes) {
                val rBase = nodeIdx * 4
                localRotations[rBase] = sx
                localRotations[rBase + 1] = 0f
                localRotations[rBase + 2] = 0f
                localRotations[rBase + 3] = cw
            }
        }

        // 4. Build local TRS & hierarchical world matrices in topological order
        for (idx in asset.topologicalOrder) {
            composeTrsMatrix(
                out = localMatrices,
                outOffset = idx * 16,
                t = localTranslations,
                tOff = idx * 3,
                q = localRotations,
                qOff = idx * 4,
                s = localScales,
                sOff = idx * 3
            )
            val parent = asset.nodes[idx].parentIndex
            if (parent < 0) {
                System.arraycopy(localMatrices, idx * 16, worldMatrices, idx * 16, 16)
            } else {
                mulMat4(
                    out = worldMatrices, outOffset = idx * 16,
                    a = worldMatrices, aOffset = parent * 16,
                    b = localMatrices, bOffset = idx * 16
                )
            }
        }

        // 5. Compute glTF 2.0 joint skinning matrices only if panel bones changed (or first init)
        if (panelsChanged || prev == null) {
            val meshNode = asset.skinnedMeshNodeIndex.coerceAtLeast(0)
            invertRigidOrAffineMat4(invMeshWorld, worldMatrices, meshNode * 16)
            for (j in 0 until jointCount) {
                val jointNode = asset.skinJoints[j]
                // tempMat = world[jointNode] * invBind[j]
                mulMat4(
                    out = tempMat, outOffset = 0,
                    a = worldMatrices, aOffset = jointNode * 16,
                    b = asset.inverseBindMatrices, bOffset = j * 16
                )
                // jointSkin[j] = inv(world[skinnedMeshNode]) * tempMat
                mulMat4(
                    out = jointSkinMatrices, outOffset = j * 16,
                    a = invMeshWorld, aOffset = 0,
                    b = tempMat, bOffset = 0
                )
            }
            if (restInitialized) {
                updateRigidPanelMatrices()
            }
        }
    }

    fun getWorldMatrixCopy(nodeIndex: Int, out16: FloatArray) {
        System.arraycopy(worldMatrices, nodeIndex * 16, out16, 0, 16)
    }

    /**
     * Computes CPU Linear Blend Skinning for a primitive of Mesh 0 into an interleaved FloatArray
     * matching [px, py, pz, nx, ny, nz, u, v, r, g, b, a, lampGroupId].
     */
    fun writeSkinnedPrimitiveVertices(primitive: GlbPrimitive, outFloats: FloatArray) {
        val vCount = primitive.vertexCount
        val pos = primitive.positions
        val norm = primitive.normals
        val uv = primitive.texCoords0
        val col = primitive.colors0
        val joints = primitive.joints0
        val weights = primitive.weights0
        val lamps = primitive.lampGroupIds

        for (v in 0 until vCount) {
            val pBase = v * 3
            val uvBase = v * 2
            val cBase = v * 4
            val oBase = v * FLOATS_PER_VERTEX

            val px = pos[pBase]
            val py = pos[pBase + 1]
            val pz = pos[pBase + 2]
            val nx = norm[pBase]
            val ny = norm[pBase + 1]
            val nz = norm[pBase + 2]

            if (joints == null || weights == null) {
                outFloats[oBase] = px
                outFloats[oBase + 1] = py
                outFloats[oBase + 2] = pz
                outFloats[oBase + 3] = nx
                outFloats[oBase + 4] = ny
                outFloats[oBase + 5] = nz
            } else {
                val w0 = weights[cBase]
                val w1 = weights[cBase + 1]
                val w2 = weights[cBase + 2]
                val w3 = weights[cBase + 3]

                var sx = 0f
                var sy = 0f
                var sz = 0f
                var snx = 0f
                var sny = 0f
                var snz = 0f

                // Unrolled weighted joint accumulation (preserves exact JOINTS_0 + WEIGHTS_0)
                if (w0 > 0.0001f) {
                    val m = joints[cBase] * 16
                    sx += w0 * (jointSkinMatrices[m] * px + jointSkinMatrices[m + 4] * py + jointSkinMatrices[m + 8] * pz + jointSkinMatrices[m + 12])
                    sy += w0 * (jointSkinMatrices[m + 1] * px + jointSkinMatrices[m + 5] * py + jointSkinMatrices[m + 9] * pz + jointSkinMatrices[m + 13])
                    sz += w0 * (jointSkinMatrices[m + 2] * px + jointSkinMatrices[m + 6] * py + jointSkinMatrices[m + 10] * pz + jointSkinMatrices[m + 14])
                    snx += w0 * (jointSkinMatrices[m] * nx + jointSkinMatrices[m + 4] * ny + jointSkinMatrices[m + 8] * nz)
                    sny += w0 * (jointSkinMatrices[m + 1] * nx + jointSkinMatrices[m + 5] * ny + jointSkinMatrices[m + 9] * nz)
                    snz += w0 * (jointSkinMatrices[m + 2] * nx + jointSkinMatrices[m + 6] * ny + jointSkinMatrices[m + 10] * nz)
                }
                if (w1 > 0.0001f) {
                    val m = joints[cBase + 1] * 16
                    sx += w1 * (jointSkinMatrices[m] * px + jointSkinMatrices[m + 4] * py + jointSkinMatrices[m + 8] * pz + jointSkinMatrices[m + 12])
                    sy += w1 * (jointSkinMatrices[m + 1] * px + jointSkinMatrices[m + 5] * py + jointSkinMatrices[m + 9] * pz + jointSkinMatrices[m + 13])
                    sz += w1 * (jointSkinMatrices[m + 2] * px + jointSkinMatrices[m + 6] * py + jointSkinMatrices[m + 10] * pz + jointSkinMatrices[m + 14])
                    snx += w1 * (jointSkinMatrices[m] * nx + jointSkinMatrices[m + 4] * ny + jointSkinMatrices[m + 8] * nz)
                    sny += w1 * (jointSkinMatrices[m + 1] * nx + jointSkinMatrices[m + 5] * ny + jointSkinMatrices[m + 9] * nz)
                    snz += w1 * (jointSkinMatrices[m + 2] * nx + jointSkinMatrices[m + 6] * ny + jointSkinMatrices[m + 10] * nz)
                }
                if (w2 > 0.0001f) {
                    val m = joints[cBase + 2] * 16
                    sx += w2 * (jointSkinMatrices[m] * px + jointSkinMatrices[m + 4] * py + jointSkinMatrices[m + 8] * pz + jointSkinMatrices[m + 12])
                    sy += w2 * (jointSkinMatrices[m + 1] * px + jointSkinMatrices[m + 5] * py + jointSkinMatrices[m + 9] * pz + jointSkinMatrices[m + 13])
                    sz += w2 * (jointSkinMatrices[m + 2] * px + jointSkinMatrices[m + 6] * py + jointSkinMatrices[m + 10] * pz + jointSkinMatrices[m + 14])
                    snx += w2 * (jointSkinMatrices[m] * nx + jointSkinMatrices[m + 4] * ny + jointSkinMatrices[m + 8] * nz)
                    sny += w2 * (jointSkinMatrices[m + 1] * nx + jointSkinMatrices[m + 5] * ny + jointSkinMatrices[m + 9] * nz)
                    snz += w2 * (jointSkinMatrices[m + 2] * nx + jointSkinMatrices[m + 6] * ny + jointSkinMatrices[m + 10] * nz)
                }
                if (w3 > 0.0001f) {
                    val m = joints[cBase + 3] * 16
                    sx += w3 * (jointSkinMatrices[m] * px + jointSkinMatrices[m + 4] * py + jointSkinMatrices[m + 8] * pz + jointSkinMatrices[m + 12])
                    sy += w3 * (jointSkinMatrices[m + 1] * px + jointSkinMatrices[m + 5] * py + jointSkinMatrices[m + 9] * pz + jointSkinMatrices[m + 13])
                    sz += w3 * (jointSkinMatrices[m + 2] * px + jointSkinMatrices[m + 6] * py + jointSkinMatrices[m + 10] * pz + jointSkinMatrices[m + 14])
                    snx += w3 * (jointSkinMatrices[m] * nx + jointSkinMatrices[m + 4] * ny + jointSkinMatrices[m + 8] * nz)
                    sny += w3 * (jointSkinMatrices[m + 1] * nx + jointSkinMatrices[m + 5] * ny + jointSkinMatrices[m + 9] * nz)
                    snz += w3 * (jointSkinMatrices[m + 2] * nx + jointSkinMatrices[m + 6] * ny + jointSkinMatrices[m + 10] * nz)
                }

                val len = sqrt(snx * snx + sny * sny + snz * snz)
                if (len > 1e-6f) {
                    val inv = 1f / len
                    snx *= inv; sny *= inv; snz *= inv
                }
                outFloats[oBase] = sx
                outFloats[oBase + 1] = sy
                outFloats[oBase + 2] = sz
                outFloats[oBase + 3] = snx
                outFloats[oBase + 4] = sny
                outFloats[oBase + 5] = snz
            }

            outFloats[oBase + 6] = uv[uvBase]
            outFloats[oBase + 7] = uv[uvBase + 1]
            outFloats[oBase + 8] = col[cBase]
            outFloats[oBase + 9] = col[cBase + 1]
            outFloats[oBase + 10] = col[cBase + 2]
            outFloats[oBase + 11] = col[cBase + 3]
            outFloats[oBase + 12] = lamps[v]
        }
    }

    /**
     * Packs static unskinned wheel primitives into the same 13-float vertex layout once.
     */
    fun writeUnskinnedPrimitiveVertices(primitive: GlbPrimitive, outFloats: FloatArray) {
        val vCount = primitive.vertexCount
        val pos = primitive.positions
        val norm = primitive.normals
        val uv = primitive.texCoords0
        val col = primitive.colors0
        for (v in 0 until vCount) {
            val pBase = v * 3
            val uvBase = v * 2
            val cBase = v * 4
            val oBase = v * FLOATS_PER_VERTEX
            outFloats[oBase] = pos[pBase]
            outFloats[oBase + 1] = pos[pBase + 1]
            outFloats[oBase + 2] = pos[pBase + 2]
            outFloats[oBase + 3] = norm[pBase]
            outFloats[oBase + 4] = norm[pBase + 1]
            outFloats[oBase + 5] = norm[pBase + 2]
            outFloats[oBase + 6] = uv[uvBase]
            outFloats[oBase + 7] = uv[uvBase + 1]
            outFloats[oBase + 8] = col[cBase]
            outFloats[oBase + 9] = col[cBase + 1]
            outFloats[oBase + 10] = col[cBase + 2]
            outFloats[oBase + 11] = col[cBase + 3]
            outFloats[oBase + 12] = 0f
        }
    }

    private fun applyClipNormalized(clipName: String, frac01: Float) {
        val clip = asset.animationsByName[clipName] ?: return
        val t = (frac01 * clip.durationSec).coerceIn(0f, max(0f, clip.durationSec))
        for (ch in clip.channels) {
            val ni = ch.targetNodeIndex
            if (ni !in 0 until nodeCount) continue
            when (ch.path) {
                "rotation" -> {
                    sampleQuatChannel(ch, t, tempQuat)
                    val b = ni * 4
                    localRotations[b] = tempQuat[0]
                    localRotations[b + 1] = tempQuat[1]
                    localRotations[b + 2] = tempQuat[2]
                    localRotations[b + 3] = tempQuat[3]
                }
                "translation" -> {
                    sampleVec3Channel(ch, t, tempVec3)
                    val b = ni * 3
                    localTranslations[b] = tempVec3[0]
                    localTranslations[b + 1] = tempVec3[1]
                    localTranslations[b + 2] = tempVec3[2]
                }
                "scale" -> {
                    sampleVec3Channel(ch, t, tempVec3)
                    val b = ni * 3
                    localScales[b] = tempVec3[0]
                    localScales[b + 1] = tempVec3[1]
                    localScales[b + 2] = tempVec3[2]
                }
            }
        }
    }

    private fun sampleQuatChannel(ch: GlbAnimationChannel, timeSec: Float, out4: FloatArray) {
        val times = ch.times
        val vals = ch.values
        if (times.isEmpty()) return
        if (times.size == 1 || timeSec <= times[0]) {
            out4[0] = vals[0]; out4[1] = vals[1]; out4[2] = vals[2]; out4[3] = vals[3]
            return
        }
        val lastIdx = times.size - 1
        if (timeSec >= times[lastIdx]) {
            val b = lastIdx * 4
            out4[0] = vals[b]; out4[1] = vals[b + 1]; out4[2] = vals[b + 2]; out4[3] = vals[b + 3]
            return
        }
        var idx = 0
        while (idx < lastIdx - 1 && timeSec > times[idx + 1]) idx++
        val dt = times[idx + 1] - times[idx]
        val alpha = if (dt > 1e-6f) ((timeSec - times[idx]) / dt).coerceIn(0f, 1f) else 0f
        if (ch.interpolation == "STEP") {
            val b = idx * 4
            out4[0] = vals[b]; out4[1] = vals[b + 1]; out4[2] = vals[b + 2]; out4[3] = vals[b + 3]
            return
        }
        val a = idx * 4
        val b = (idx + 1) * 4
        slerp(
            vals[a], vals[a + 1], vals[a + 2], vals[a + 3],
            vals[b], vals[b + 1], vals[b + 2], vals[b + 3],
            alpha,
            out4
        )
    }

    private fun sampleVec3Channel(ch: GlbAnimationChannel, timeSec: Float, out3: FloatArray) {
        val times = ch.times
        val vals = ch.values
        if (times.isEmpty()) return
        if (times.size == 1 || timeSec <= times[0]) {
            out3[0] = vals[0]; out3[1] = vals[1]; out3[2] = vals[2]
            return
        }
        val lastIdx = times.size - 1
        if (timeSec >= times[lastIdx]) {
            val b = lastIdx * 3
            out3[0] = vals[b]; out3[1] = vals[b + 1]; out3[2] = vals[b + 2]
            return
        }
        var idx = 0
        while (idx < lastIdx - 1 && timeSec > times[idx + 1]) idx++
        val dt = times[idx + 1] - times[idx]
        val alpha = if (dt > 1e-6f && ch.interpolation != "STEP") ((timeSec - times[idx]) / dt).coerceIn(0f, 1f) else 0f
        val a = idx * 3
        val b = (idx + 1) * 3
        out3[0] = vals[a] + (vals[b] - vals[a]) * alpha
        out3[1] = vals[a + 1] + (vals[b + 1] - vals[a + 1]) * alpha
        out3[2] = vals[a + 2] + (vals[b + 2] - vals[a + 2]) * alpha
    }

    private fun slerp(
        ax: Float, ay: Float, az: Float, aw: Float,
        bxIn: Float, byIn: Float, bzIn: Float, bwIn: Float,
        t: Float,
        out4: FloatArray
    ) {
        var bx = bxIn; var by = byIn; var bz = bzIn; var bw = bwIn
        var dot = ax * bx + ay * by + az * bz + aw * bw
        if (dot < 0f) {
            dot = -dot
            bx = -bx; by = -by; bz = -bz; bw = -bw
        }
        if (dot > 0.9995f) {
            var rx = ax + t * (bx - ax)
            var ry = ay + t * (by - ay)
            var rz = az + t * (bz - az)
            var rw = aw + t * (bw - aw)
            val len = sqrt(rx * rx + ry * ry + rz * rz + rw * rw)
            val inv = if (len > 1e-6f) 1f / len else 1f
            out4[0] = rx * inv; out4[1] = ry * inv; out4[2] = rz * inv; out4[3] = rw * inv
            return
        }
        val theta0 = acos(dot.coerceIn(-1f, 1f))
        val sinTheta0 = sin(theta0)
        val theta = theta0 * t
        val sinTheta = sin(theta)
        val s0 = cos(theta) - dot * sinTheta / sinTheta0
        val s1 = sinTheta / sinTheta0
        out4[0] = s0 * ax + s1 * bx
        out4[1] = s0 * ay + s1 * by
        out4[2] = s0 * az + s1 * bz
        out4[3] = s0 * aw + s1 * bw
    }

    private fun composeTrsMatrix(
        out: FloatArray, outOffset: Int,
        t: FloatArray, tOff: Int,
        q: FloatArray, qOff: Int,
        s: FloatArray, sOff: Int
    ) {
        val x = q[qOff]; val y = q[qOff + 1]; val z = q[qOff + 2]; val w = q[qOff + 3]
        val sx = s[sOff]; val sy = s[sOff + 1]; val sz = s[sOff + 2]
        val x2 = x + x; val y2 = y + y; val z2 = z + z
        val xx = x * x2; val xy = x * y2; val xz = x * z2
        val yy = y * y2; val yz = y * z2; val zz = z * z2
        val wx = w * x2; val wy = w * y2; val wz = w * z2

        out[outOffset] = (1f - (yy + zz)) * sx
        out[outOffset + 1] = (xy + wz) * sx
        out[outOffset + 2] = (xz - wy) * sx
        out[outOffset + 3] = 0f

        out[outOffset + 4] = (xy - wz) * sy
        out[outOffset + 5] = (1f - (xx + zz)) * sy
        out[outOffset + 6] = (yz + wx) * sy
        out[outOffset + 7] = 0f

        out[outOffset + 8] = (xz + wy) * sz
        out[outOffset + 9] = (yz - wx) * sz
        out[outOffset + 10] = (1f - (xx + yy)) * sz
        out[outOffset + 11] = 0f

        out[outOffset + 12] = t[tOff]
        out[outOffset + 13] = t[tOff + 1]
        out[outOffset + 14] = t[tOff + 2]
        out[outOffset + 15] = 1f
    }

    private fun mulMat4(
        out: FloatArray, outOffset: Int,
        a: FloatArray, aOffset: Int,
        b: FloatArray, bOffset: Int
    ) {
        for (col in 0..3) {
            val b0 = b[bOffset + col * 4]
            val b1 = b[bOffset + col * 4 + 1]
            val b2 = b[bOffset + col * 4 + 2]
            val b3 = b[bOffset + col * 4 + 3]
            val cOff = outOffset + col * 4
            out[cOff] = a[aOffset] * b0 + a[aOffset + 4] * b1 + a[aOffset + 8] * b2 + a[aOffset + 12] * b3
            out[cOff + 1] = a[aOffset + 1] * b0 + a[aOffset + 5] * b1 + a[aOffset + 9] * b2 + a[aOffset + 13] * b3
            out[cOff + 2] = a[aOffset + 2] * b0 + a[aOffset + 6] * b1 + a[aOffset + 10] * b2 + a[aOffset + 14] * b3
            out[cOff + 3] = a[aOffset + 3] * b0 + a[aOffset + 7] * b1 + a[aOffset + 11] * b2 + a[aOffset + 15] * b3
        }
    }

    private fun invertRigidOrAffineMat4(out: FloatArray, m: FloatArray, mOff: Int) {
        // Exact 4x4 cofactor/determinant inverse (safe even with arbitrary non-uniform scale)
        val m00 = m[mOff]; val m01 = m[mOff + 4]; val m02 = m[mOff + 8]; val m03 = m[mOff + 12]
        val m10 = m[mOff + 1]; val m11 = m[mOff + 5]; val m12 = m[mOff + 9]; val m13 = m[mOff + 13]
        val m20 = m[mOff + 2]; val m21 = m[mOff + 6]; val m22 = m[mOff + 10]; val m23 = m[mOff + 14]
        val m30 = m[mOff + 3]; val m31 = m[mOff + 7]; val m32 = m[mOff + 11]; val m33 = m[mOff + 15]

        val a00 = m00 * m11 - m01 * m10
        val a01 = m00 * m12 - m02 * m10
        val a02 = m00 * m13 - m03 * m10
        val a03 = m01 * m12 - m02 * m11
        val a04 = m01 * m13 - m03 * m11
        val a05 = m02 * m13 - m03 * m12
        val b00 = m20 * m31 - m21 * m30
        val b01 = m20 * m32 - m22 * m30
        val b02 = m20 * m33 - m23 * m30
        val b03 = m21 * m32 - m22 * m31
        val b04 = m21 * m33 - m23 * m31
        val b05 = m22 * m33 - m23 * m32

        val det = a00 * b05 - a01 * b04 + a02 * b03 + a03 * b02 - a04 * b01 + a05 * b00
        if (abs(det) < 1e-12f) {
            for (i in 0..15) out[i] = if (i % 5 == 0) 1f else 0f
            return
        }
        val invDet = 1f / det
        out[0] = (m11 * b05 - m12 * b04 + m13 * b03) * invDet
        out[4] = (-m01 * b05 + m02 * b04 - m03 * b03) * invDet
        out[8] = (m31 * a05 - m32 * a04 + m33 * a03) * invDet
        out[12] = (-m21 * a05 + m22 * a04 - m23 * a03) * invDet

        out[1] = (-m10 * b05 + m12 * b02 - m13 * b01) * invDet
        out[5] = (m00 * b05 - m02 * b02 + m03 * b01) * invDet
        out[9] = (-m30 * a05 + m32 * a02 - m33 * a01) * invDet
        out[13] = (m20 * a05 - m22 * a02 + m23 * a01) * invDet

        out[2] = (m10 * b04 - m11 * b02 + m13 * b00) * invDet
        out[6] = (-m00 * b04 + m01 * b02 - m03 * b00) * invDet
        out[10] = (m30 * a04 - m31 * a02 + m33 * a00) * invDet
        out[14] = (-m20 * a04 + m21 * a02 - m23 * a00) * invDet

        out[3] = (-m10 * b03 + m11 * b01 - m12 * b00) * invDet
        out[7] = (m00 * b03 - m01 * b01 + m02 * b00) * invDet
        out[11] = (-m30 * a03 + m31 * a01 - m32 * a00) * invDet
        out[15] = (m20 * a03 - m21 * a01 + m22 * a00) * invDet
    }
}
