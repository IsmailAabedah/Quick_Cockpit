package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.ObdDiagnosticState
import com.example.model.AppLanguage
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.LauncherSettings
import com.example.model.LightsState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.VehicleState
import com.example.ui.screens.VehicleDetailsScreen
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import com.example.vehicle.gl3d.GlGpuCapabilityProbe
import com.example.vehicle.gl3d.GlbAlphaMode
import com.example.vehicle.gl3d.GlbModelParser
import com.example.vehicle.gl3d.GlbSkinAndAnimationEvaluator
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

    private fun loadRealAsset() =
        ApplicationProvider.getApplicationContext<Context>().assets
            .open(GlbModelParser.ASSET_PATH)
            .use { GlbModelParser.parseStream(it) }

    @Test
    fun stage1_glbAssetMatchesExactBakuSaipaQuickFacts() {
        val asset = loadRealAsset()

        assertEquals(64, asset.nodes.size)
        assertEquals(2, asset.meshes.size)
        assertEquals(31, asset.meshes[0].primitives.size)
        assertEquals(4, asset.meshes[1].primitives.size)
        assertEquals(58, asset.skinJoints.size)
        assertEquals(20, asset.materials.size)
        assertEquals(12, asset.images.size)
        assertEquals(8, asset.animations.size)

        val expectedClips = setOf(
            "Open_Driver_Front_Door",
            "Open_Passenger_Front_Door",
            "Open_Driver_Rear_Door",
            "Open_Passenger_Rear_Door",
            "Open_Hood",
            "Open_Trunk",
            "Demo_Open_All_Panels",
            "Wheel_Spin_Demo"
        )
        assertEquals(expectedClips, asset.animationsByName.keys)

        // Verify original black roof + red accent materials + glass alpha blend preserved
        val roofMat = asset.materials.first { it.name == "Roof_Black_Glossy" }
        assertTrue(roofMat.baseColorFactor[0] < 0.05f && roofMat.baseColorFactor[1] < 0.05f && roofMat.baseColorFactor[2] < 0.05f)
        val redAccent = asset.materials.first { it.name == "YFT_Shader_17_red" }
        assertTrue(redAccent.baseColorImageIndex >= 0)
        assertEquals(GlbAlphaMode.BLEND, asset.materials.first { it.name == "YFT_Shader_12_Glass" }.alphaMode)

        // Verify Mesh 0 retains unmodified JOINTS_0 & WEIGHTS_0 and 16-bit indices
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
        composeRule.onNodeWithTag("render_mode_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("reset_camera_btn").assertIsDisplayed()

        // Toggling Canvas fallback & Hood Preview must never crash
        composeRule.onNodeWithTag("hood_preview_toggle").performClick()
        composeRule.onNodeWithTag("render_mode_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vehicle_canvas_fallback").assertIsDisplayed()
    }
}
