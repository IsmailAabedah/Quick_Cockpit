package com.example.vehicle.sprite

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.core.app.ApplicationProvider
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36])
class GroundPoolCanvasRendererTest {

    @Test
    fun projectedLightCanExtendBeyondVehicleFrameButRespectsViewportClip() {
        val viewport = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val pool = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        val canvas = Canvas(viewport)
        val vehicleFrame = RectF(20f, 20f, 40f, 40f)
        val transform = Matrix().apply {
            setValues(
                floatArrayOf(
                    4f, 0f, 10f,
                    0f, 4f, 10f,
                    0f, 0f, 1f
                )
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 73
        }

        try {
            // Simulate the View's outer viewport. The vehicle frame is intentionally smaller.
            canvas.clipRect(0f, 0f, 45f, 100f)
            GroundPoolCanvasRenderer.draw(
                canvas = canvas,
                bitmap = pool,
                transform = transform,
                alpha = 128,
                paint = paint
            )

            assertFalse("The extended light sample must be outside the vehicle frame", vehicleFrame.contains(15f, 25f))
            assertEquals("The requested sensor alpha must be applied", 128, Color.alpha(viewport.getPixel(15, 25)))
            assertTrue("The light must remain visible outside the vehicle frame", Color.alpha(viewport.getPixel(15, 25)) > 0)
            assertTrue("The light must also cover the vehicle-frame area", Color.alpha(viewport.getPixel(30, 30)) > 0)
            assertTrue("The light must reach the viewport edge while still inside its clip", Color.alpha(viewport.getPixel(44, 30)) > 0)
            assertEquals("The outer viewport clip must prevent drawing beyond its bounds", Color.TRANSPARENT, viewport.getPixel(46, 30))
            assertEquals("The caller's Paint alpha must be restored", 73, paint.alpha)
        } finally {
            pool.recycle()
            viewport.recycle()
        }
    }


    @Test
    fun actualOrbitGroundProjectionsExtendBeyondTheVehicleSpriteBounds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val frameWidth = manifest.frameWidth.toFloat()
        val frameHeight = manifest.frameHeight.toFloat()
        val textureWidth = manifest.ground.textureWidth.toFloat()
        val textureHeight = manifest.ground.textureHeight.toFloat()

        val framesWithExtendedProjection = manifest.ground.matrices.count { matrix ->
            val corners = listOf(
                0f to 0f,
                textureWidth to 0f,
                0f to textureHeight,
                textureWidth to textureHeight
            )
            corners.any { (x, y) ->
                val projectedX = matrix[0] * x + matrix[1] * y + matrix[2]
                val projectedY = matrix[3] * x + matrix[4] * y + matrix[5]
                projectedX < 0f || projectedX > frameWidth ||
                    projectedY < 0f || projectedY > frameHeight
            }
        }

        assertTrue(
            "Ground-light projections must retain their intended area outside the car sprite",
            framesWithExtendedProjection > 0
        )
    }

    @Test
    fun recycledBitmapAndZeroAlphaAreIgnored() {
        val viewport = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(viewport)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val transform = Matrix()
        val recycled = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply { recycle() }
        val valid = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

        try {
            GroundPoolCanvasRenderer.draw(canvas, recycled, transform, 255, paint)
            GroundPoolCanvasRenderer.draw(canvas, valid, transform, 0, paint)
            assertEquals(Color.TRANSPARENT, viewport.getPixel(0, 0))
        } finally {
            valid.recycle()
            viewport.recycle()
        }
    }
}
