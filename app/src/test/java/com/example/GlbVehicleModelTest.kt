package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.ObdDiagnosticState
import com.example.model.AppLanguage
import com.example.model.DashboardLayoutType
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.LauncherSettings
import com.example.model.LightsState
import com.example.model.LiveTripMetrics
import com.example.model.MediaState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.VehicleState
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.VehicleDetailsScreen
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import com.example.vehicle.gl3d.GlGpuCapabilityProbe
import com.example.vehicle.gl3d.GlbAlphaMode
import com.example.vehicle.gl3d.GlbLightweightScene
import com.example.vehicle.gl3d.GlbModelParser
import com.example.vehicle.gl3d.GlbSkinAndAnimationEvaluator
import com.example.vehicle.gl3d.LampGroupId
import com.example.vehicle.gl3d.RigidPanelGroup
import com.example.vehicle.gl3d.SurfaceShaderType
import com.example.vehicle.gl3d.VehicleLightingUniforms
import com.example.vehicle.gl3d.VehiclePanelPose
import com.example.vehicle.gl3d.WheelKinematics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
class GlbVehicleModelTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun loadRealAsset(): com.example.vehicle.gl3d.GlbVehicleAsset {
        val assets = ApplicationProvider.getApplicationContext<Context>().assets
        val controlMap = assets.open(GlbModelParser.CONTROL_MAP_ASSET_PATH).use {
            GlbModelParser.parseControlMapJson(it.readBytes().toString(Charsets.UTF_8))
        }
        return assets.open(GlbModelParser.ASSET_PATH).use {
            GlbModelParser.parseStream(it, controlMap)
        }
    }

    @Test
    fun stage1_glbAssetMatchesExactRefinedModelAndControlMapFacts() {
        val asset = loadRealAsset()
        val controlMap = asset.controlMap
        assertNotNull("Expected parsed Control Map JSON", controlMap)
        assertEquals("Quick_White_Black_Saipa_Refined.glb", controlMap!!.modelFile)
        assertEquals(58, controlMap.skeletonJoints)
        assertEquals(58, controlMap.bonesByIndex.size)

        assertEquals(64, asset.nodes.size)
        assertEquals(5, asset.meshes.size)
        assertEquals(17, asset.meshes[0].primitives.size)
        assertEquals(4, asset.wheelInstanceNodes.size)
        assertEquals(58, asset.skinJoints.size)
        assertEquals(15, asset.materials.size)
        assertEquals(0, asset.images.size)
        assertEquals(14, asset.animations.size)
        assertEquals(controlMap.animations.toSet(), asset.animationsByName.keys)

        // Verify original refined PBR finishes: Pearl White body, Gloss Black roof, Matte Black grille, Silver badge, Black seats, Smoked Glass
        val whiteBody = asset.materials.first { it.name == "Pearl White – Body Paint" }
        assertTrue(whiteBody.baseColorFactor[0] > 0.98f && whiteBody.baseColorFactor[1] > 0.98f && whiteBody.baseColorFactor[2] > 0.98f)
        val roofMat = asset.materials.first { it.name == "Gloss Black – Two Tone Roof" }
        assertTrue(roofMat.baseColorFactor[0] < 0.05f && roofMat.baseColorFactor[1] < 0.05f && roofMat.baseColorFactor[2] < 0.05f)
        assertEquals(GlbAlphaMode.BLEND, asset.materials.first { it.name == "Deep Smoked Blue Grey Glass" }.alphaMode)

        // Verify Mesh 0 retains unmodified JOINTS_0 & WEIGHTS_0
        val prim0 = asset.meshes[0].primitives[0]
        assertNotNull(prim0.joints0)
        assertNotNull(prim0.weights0)
        assertEquals(prim0.vertexCount * 4, prim0.joints0!!.size)
        assertEquals(prim0.vertexCount * 4, prim0.weights0!!.size)

        // Verify glTF rest-pose skin matrices match Identity matrix (proves zero joint offset bug)
        val evaluator = GlbSkinAndAnimationEvaluator(asset)
        for (j in 0 until asset.skinJoints.size) {
            val base = j * 16
            for (c in 0..3) {
                for (r in 0..3) {
                    val expected = if (c == r) 1f else 0f
                    val actual = evaluator.jointSkinMatrices[base + c * 4 + r]
                    assertTrue(
                        "Joint $j ($c,$r) expected=$expected got=$actual",
                        abs(actual - expected) < 1e-3f
                    )
                }
            }
        }
    }

    @Test
    fun stage2_eachDoorHoodTrunkAnimatesIndependentlyWithChildHierarchyAndWheelsSpin() {
        val asset = loadRealAsset()
        val evaluator = GlbSkinAndAnimationEvaluator(asset)

        fun snapshotJointMatrix(nodeName: String): FloatArray {
            val nodeIdx = asset.nodeIndexByName.getValue(nodeName)
            val jointIdx = asset.skinJoints.indexOf(nodeIdx)
            assertTrue("Missing skin joint for $nodeName", jointIdx >= 0)
            return evaluator.jointSkinMatrices.copyOfRange(jointIdx * 16, jointIdx * 16 + 16)
        }

        val restDoorFl = snapshotJointMatrix("door_dside_f")
        val restWindowFl = snapshotJointMatrix("window_lf")
        val restHandleFl = snapshotJointMatrix("handle_dside_f")
        val restDoorFr = snapshotJointMatrix("door_pside_f")
        val restDoorRl = snapshotJointMatrix("door_dside_r")
        val restDoorRr = snapshotJointMatrix("door_pside_r")
        val restBonnet = snapshotJointMatrix("bonnet")
        val restBoot = snapshotJointMatrix("boot")
        val restBrakeM = snapshotJointMatrix("brakelight_m")

        // 1. Open only Driver Front Door -> door_dside_f + children move; others remain at rest
        evaluator.evaluate(VehiclePanelPose(frontLeftDoorFrac = 1f))
        assertFalse(restDoorFl.contentEquals(snapshotJointMatrix("door_dside_f")))
        assertFalse(restWindowFl.contentEquals(snapshotJointMatrix("window_lf")))
        assertFalse(restHandleFl.contentEquals(snapshotJointMatrix("handle_dside_f")))
        assertTrue(restDoorFr.contentEquals(snapshotJointMatrix("door_pside_f")))
        assertTrue(restDoorRl.contentEquals(snapshotJointMatrix("door_dside_r")))
        assertTrue(restDoorRr.contentEquals(snapshotJointMatrix("door_pside_r")))
        assertTrue(restBoot.contentEquals(snapshotJointMatrix("boot")))

        // 2. Open only Passenger Front Door
        evaluator.evaluate(VehiclePanelPose(frontRightDoorFrac = 1f))
        assertFalse(restDoorFr.contentEquals(snapshotJointMatrix("door_pside_f")))
        assertTrue(restDoorFl.contentEquals(snapshotJointMatrix("door_dside_f")))

        // 3. Open only Rear Left Door
        evaluator.evaluate(VehiclePanelPose(rearLeftDoorFrac = 1f))
        assertFalse(restDoorRl.contentEquals(snapshotJointMatrix("door_dside_r")))
        assertTrue(restDoorRr.contentEquals(snapshotJointMatrix("door_pside_r")))

        // 4. Open only Rear Right Door
        evaluator.evaluate(VehiclePanelPose(rearRightDoorFrac = 1f))
        assertFalse(restDoorRr.contentEquals(snapshotJointMatrix("door_pside_r")))
        assertTrue(restDoorRl.contentEquals(snapshotJointMatrix("door_dside_r")))

        // 5. Open Trunk -> boot AND child brakelight_m move together cleanly
        evaluator.evaluate(VehiclePanelPose(trunkFrac = 1f))
        assertFalse(restBoot.contentEquals(snapshotJointMatrix("boot")))
        assertFalse(restBrakeM.contentEquals(snapshotJointMatrix("brakelight_m")))
        assertTrue(restBonnet.contentEquals(snapshotJointMatrix("bonnet")))

        // 6. Open Hood Preview -> bonnet moves cleanly without affecting doors/trunk
        evaluator.evaluate(VehiclePanelPose(hoodPreviewFrac = 1f))
        assertFalse(restBonnet.contentEquals(snapshotJointMatrix("bonnet")))
        assertTrue(restBoot.contentEquals(snapshotJointMatrix("boot")))

        // 7. Wheel rotation kinematics: stationary stops, driving advances cleanly without dirtying body skinning!
        evaluator.evaluate(VehiclePanelPose(wheelSpinAngleRad = 0f))
        evaluator.markClean()
        val wheelNodeIdx = asset.wheelInstanceNodes.first()
        val wheelRestWorld = FloatArray(16).also { evaluator.getWorldMatrixCopy(wheelNodeIdx, it) }

        val stoppedAngle = WheelKinematics.advanceWheelAngleRad(0.5f, speedKmh = 0, isReverse = false, deltaSec = 0.016f)
        assertEquals(0.5f, stoppedAngle, 1e-6f)

        val movingFwdAngle = WheelKinematics.advanceWheelAngleRad(0f, speedKmh = 60, isReverse = false, deltaSec = 0.05f)
        assertNotEquals(0f, movingFwdAngle, 1e-4f)

        evaluator.evaluate(VehiclePanelPose(wheelSpinAngleRad = movingFwdAngle))
        val wheelSpunWorld = FloatArray(16).also { evaluator.getWorldMatrixCopy(wheelNodeIdx, it) }
        assertFalse(wheelRestWorld.contentEquals(wheelSpunWorld))
        assertFalse("Spinning wheels alone must not force CPU body re-skinning", evaluator.panelsDirty)
    }

    @Test
    fun stage3_vehicleStateMapsPanelsAndLightsAccuratelyAndDetailsScreenRendersSafely() {
        val state = VehicleState(
            speedKmh = SignalValue(72, SignalStatus.LIVE),
            doors = DoorsState(
                frontLeft = DoorOpenState.OPEN,
                frontRight = DoorOpenState.CLOSED,
                rearLeft = DoorOpenState.CLOSED,
                rearRight = DoorOpenState.OPEN,
                trunk = DoorOpenState.OPEN
            ),
            lights = LightsState(
                drl = true,
                lowBeam = true,
                highBeam = false,
                leftIndicatorActive = true,
                hazardActive = false,
                brakeLamp = true,
                reverseLamp = true
            ),
            isInReverse = true
        )

        val pose = VehiclePanelPose.targetPanelPoseFromState(
            vehicleState = state,
            hoodPreviewOpen = false,
            wheelSpinAngleRad = 1.2f
        )
        assertEquals(1f, pose.frontLeftDoorFrac, 1e-5f)
        assertEquals(0f, pose.frontRightDoorFrac, 1e-5f)
        assertEquals(0f, pose.rearLeftDoorFrac, 1e-5f)
        assertEquals(1f, pose.rearRightDoorFrac, 1e-5f)
        assertEquals(1f, pose.trunkFrac, 1e-5f)
        assertEquals(0f, pose.hoodPreviewFrac, 1e-5f)

        val uniforms = VehicleLightingUniforms.fromVehicleState(state, blinkWave01 = 0.9f)
        assertEquals(0.90f, uniforms.headlightGlow, 1e-4f)
        assertEquals(0.90f, uniforms.leftIndicatorGlow, 1e-4f)
        assertEquals(0.0f, uniforms.rightIndicatorGlow, 1e-4f)
        assertEquals(1.25f, uniforms.taillightGlow, 1e-4f)
        assertEquals(1.35f, uniforms.brakeGlow, 1e-4f)
        assertEquals(1.25f, uniforms.reverseGlow, 1e-4f)

        assertEquals(2, GlGpuCapabilityProbe.parseEsMajorVersion("OpenGL ES 2.0 build 1.9"))
        assertEquals(3, GlGpuCapabilityProbe.parseEsMajorVersion("OpenGL ES 3.2 v1"))

        composeRule.setContent {
            val settings = LauncherSettings(language = AppLanguage.AR)
            QuickCockpitTheme(settings = settings, illuminationOn = false) {
                VehicleDetailsScreen(
                    vehicleState = state,
                    obdState = ObdDiagnosticState(),
                    settings = settings,
                    strings = LocalizedStrings.get(settings.language),
                    onOpenFactoryCarSettings = {},
                    onDiscoverObd = {},
                    onConnectWifiObd = {},
                    onDisconnectObd = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hood_preview_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("render_mode_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("reset_camera_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("vehicle_glb_viewport").assertIsDisplayed()
        composeRule.onNodeWithTag("vehicle_canvas_fallback").assertDoesNotExist()

        // Toggling Hood & Reset Camera must keep 3D viewport visible without vanishing
        composeRule.onNodeWithTag("hood_preview_toggle").performClick()
        composeRule.onNodeWithTag("reset_camera_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vehicle_glb_viewport").assertIsDisplayed()
        composeRule.onNodeWithTag("vehicle_canvas_fallback").assertDoesNotExist()
    }

    @Test
    fun stage4_lightweightSceneDecimatesSafelyWithoutDeletingPartsAndMatchesSkinning() {
        val asset = loadRealAsset()
        val scene = GlbLightweightScene.buildFrom(asset)

        // Zero-deletion policy: nothing culled, while multi-resolution LOD reduces ~188k raw triangles smoothly
        assertEquals(0, scene.stats.hiddenCulledTriangles)
        assertTrue("Expected rawTriangles > 180000, got ${scene.stats.rawTriangles}", scene.stats.rawTriangles > 180000)
        assertTrue(
            "Expected optimized tris between 15000..42000 (from ${scene.stats.rawTriangles}), got ${scene.stats.optimizedTriangles}",
            scene.stats.optimizedTriangles in 15000..42000
        )
        assertEquals(8, scene.wheelBatches.size)

        val allBatches = scene.opaqueBodyBatches + scene.blendBodyBatches + scene.wheelBatches
        assertTrue(allBatches.isNotEmpty())
        allBatches.forEach { batch ->
            assertTrue("16-bit VBO vertex limit exceeded: ${batch.vertexCount}", batch.vertexCount <= 65535)
            for (f in batch.interleavedFloats) {
                assertTrue("Non-finite float detected in ${batch.panelGroup}/${batch.material.name}", f.isFinite())
            }
        }

        // Verify all key PBR finishes, mirrors, emblem, seats, & crystal glass/lamp shaders survived optimization
        assertTrue(allBatches.any { it.material.name == "Pearl White – Body Paint" })
        assertTrue(allBatches.any { it.material.name == "Gloss Black – Two Tone Roof" })
        assertTrue(allBatches.any { it.material.name == "Matte Black – Exterior Plastic" })
        assertTrue(allBatches.any { it.material.name == "Black Interior Upholstery" })
        assertTrue(allBatches.any { it.material.name == "Machined Silver Alloy" })
        assertTrue(allBatches.any { it.material.name == "White Mirror Housing" && it.panelGroup == RigidPanelGroup.DOOR_FL })
        assertTrue(allBatches.any { it.material.name == "White Mirror Housing" && it.panelGroup == RigidPanelGroup.DOOR_FR })
        assertTrue(allBatches.any { it.surfaceType == SurfaceShaderType.WINDOW_GLASS })
        assertTrue(allBatches.any { it.surfaceType == SurfaceShaderType.LAMP_CLEAR_LENS })
        assertTrue(allBatches.any { it.surfaceType == SurfaceShaderType.LAMP_JEWEL_REFLECTOR })

        val presentLampIds = HashSet<Float>()
        var leftIndVerts = 0
        var rightIndVerts = 0
        var reverseVerts = 0
        for (batch in scene.opaqueBodyBatches + scene.blendBodyBatches) {
            var idx = 12
            while (idx < batch.interleavedFloats.size) {
                val lid = batch.interleavedFloats[idx]
                presentLampIds.add(lid)
                if (lid == LampGroupId.LEFT_INDICATOR.shaderId) leftIndVerts++
                if (lid == LampGroupId.RIGHT_INDICATOR.shaderId) rightIndVerts++
                if (lid == LampGroupId.REVERSE_LIGHT.shaderId) reverseVerts++
                idx += 13
            }
        }
        assertTrue(presentLampIds.contains(LampGroupId.HEADLIGHT.shaderId))
        assertTrue(presentLampIds.contains(LampGroupId.LEFT_INDICATOR.shaderId))
        assertTrue(presentLampIds.contains(LampGroupId.RIGHT_INDICATOR.shaderId))
        assertTrue(presentLampIds.contains(LampGroupId.TAILLIGHT.shaderId))
        assertTrue(presentLampIds.contains(LampGroupId.BRAKE_HIGH_MOUNT.shaderId))
        assertTrue(presentLampIds.contains(LampGroupId.REVERSE_LIGHT.shaderId))
        assertTrue("Expected crisp left indicator + side repeater geometry (>=40 verts), got $leftIndVerts", leftIndVerts >= 40)
        assertTrue("Expected crisp right indicator + side repeater geometry (>=40 verts), got $rightIndVerts", rightIndVerts >= 40)
        assertTrue("Expected crisp reverse lens geometry (>=40 verts), got $reverseVerts", reverseVerts >= 40)

        // Verify GPU Rigid Panel Matrices produce identical world vertex positions to full 58-joint CPU skinning!
        val evaluator = GlbSkinAndAnimationEvaluator(asset)
        val openAllPose = VehiclePanelPose(
            frontLeftDoorFrac = 1f,
            frontRightDoorFrac = 1f,
            rearLeftDoorFrac = 1f,
            rearRightDoorFrac = 1f,
            hoodPreviewFrac = 1f,
            trunkFrac = 1f
        )
        evaluator.evaluate(openAllPose)

        val skinnedWorld = FloatArray(16)
        evaluator.getWorldMatrixCopy(asset.skinnedMeshNodeIndex, skinnedWorld)
        val rigidModel = FloatArray(16)

        fun transformColMajor(m: FloatArray, off: Int, x: Float, y: Float, z: Float): FloatArray {
            return floatArrayOf(
                m[off + 0] * x + m[off + 4] * y + m[off + 8] * z + m[off + 12],
                m[off + 1] * x + m[off + 5] * y + m[off + 9] * z + m[off + 13],
                m[off + 2] * x + m[off + 6] * y + m[off + 10] * z + m[off + 14]
            )
        }

        val checkPairs = listOf(
            RigidPanelGroup.DOOR_FL to "door_dside_f",
            RigidPanelGroup.DOOR_FL to "window_lf",
            RigidPanelGroup.DOOR_FL to "handle_dside_f",
            RigidPanelGroup.DOOR_FR to "door_pside_f",
            RigidPanelGroup.DOOR_RL to "door_dside_r",
            RigidPanelGroup.DOOR_RR to "door_pside_r",
            RigidPanelGroup.BONNET to "bonnet",
            RigidPanelGroup.BOOT to "boot",
            RigidPanelGroup.BOOT to "brakelight_m",
            RigidPanelGroup.BOOT to "reversinglight_l"
        )

        val testPt = floatArrayOf(-0.72f, 0.45f, 0.28f)
        for ((group, nodeName) in checkPairs) {
            val nodeIdx = asset.nodeIndexByName.getValue(nodeName)
            val jointIdx = asset.skinJoints.indexOf(nodeIdx)
            assertTrue(jointIdx >= 0)

            evaluator.getRigidPanelMatrixCopy(group, rigidModel)
            val rigidWorldPt = transformColMajor(rigidModel, 0, testPt[0], testPt[1], testPt[2])

            val skinnedLocalPt = transformColMajor(evaluator.jointSkinMatrices, jointIdx * 16, testPt[0], testPt[1], testPt[2])
            val cpuSkinnedWorldPt = transformColMajor(skinnedWorld, 0, skinnedLocalPt[0], skinnedLocalPt[1], skinnedLocalPt[2])

            for (axis in 0..2) {
                assertTrue(
                    "Mismatch for $group / $nodeName axis $axis: rigid=${rigidWorldPt[axis]} vs skin=${cpuSkinnedWorldPt[axis]}",
                    abs(rigidWorldPt[axis] - cpuSkinnedWorldPt[axis]) < 1e-4f
                )
            }
        }
    }

    @Test
    fun stage5_dashboardDefaultHomeThemeDisplaysReal3dGlbViewport() {
        val state = VehicleState(
            speedKmh = SignalValue(42, SignalStatus.LIVE),
            doors = DoorsState(frontLeft = DoorOpenState.OPEN),
            lights = LightsState(lowBeam = true, leftIndicatorActive = true)
        )
        val settings = LauncherSettings(
            language = AppLanguage.AR,
            layout = DashboardLayoutType.LUXURY_COCKPIT,
            showVehicleGraphic = true
        )
        composeRule.setContent {
            QuickCockpitTheme(settings = settings, illuminationOn = false) {
                DashboardScreen(
                    vehicleState = state,
                    mediaState = MediaState(),
                    liveTrip = LiveTripMetrics(),
                    activeAlerts = emptyList(),
                    pinnedApps = emptyList(),
                    settings = settings,
                    previewLayout = null,
                    strings = LocalizedStrings.get(settings.language),
                    loadAppIcon = { _, _ -> null },
                    onApplyPreview = {},
                    onCancelPreview = {},
                    onSelectMediaSource = {},
                    onPlayPause = {},
                    onNext = {},
                    onPrev = {},
                    onOpenFactoryMedia = {},
                    onLaunchNav = {},
                    onLaunchPhoneLink = {},
                    onLaunchApp = {},
                    onNavigate = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vehicle_glb_viewport").assertIsDisplayed()
        composeRule.onNodeWithTag("vehicle_canvas_fallback").assertDoesNotExist()
    }
}
