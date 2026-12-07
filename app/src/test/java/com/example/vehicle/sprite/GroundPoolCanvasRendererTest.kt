package com.example.vehicle.sprite

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36])
class GroundPoolCanvasRendererTest {

    @Test
    fun projectedLightExtendsBeyondVehicleFrameWithoutChangingViewportClip() {
        val viewport = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val pool = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        val canvas = Canvas(viewport)
        val vehicleFrame = RectF(20f, 5f, 40f, 25f)
        val transform = Matrix().apply {
            setTranslate(5f, 5f)
        }
        val projectedPoolBounds = RectF(0f, 0f, pool.width.toFloat(), pool.height.toFloat())
        transform.mapRect(projectedPoolBounds)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 73
        }

        try {
            assertTrue(
                "The projected light must extend beyond the vehicle frame",
                projectedPoolBounds.left < vehicleFrame.left
            )
            assertTrue(
                "The projected light must also extend beyond the opposite vehicle edge",
                projectedPoolBounds.right > vehicleFrame.right
            )

            // Simulate the outer Viewport clip. The renderer must retain, not replace, this clip.
            canvas.clipRect(0f, 0f, 35f, 100f)
            val clipBefore = Rect()
            assertTrue(canvas.getClipBounds(clipBefore))
            val saveCountBefore = canvas.saveCount

            GroundPoolCanvasRenderer.draw(
                canvas = canvas,
                bitmap = pool,
                transform = transform,
                alpha = 128,
                paint = paint
            )

            val clipAfter = Rect()
            assertTrue(canvas.getClipBounds(clipAfter))
            assertEquals("The renderer must preserve the caller's viewport clip", clipBefore, clipAfter)
            assertEquals("The renderer must restore its Canvas save stack", saveCountBefore, canvas.saveCount)
            assertTrue(
                "The light must be visible outside the vehicle frame",
                Color.alpha(viewport.getPixel(15, 10)) > 0
            )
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
