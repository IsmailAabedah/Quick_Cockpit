package com.example.vehicle.gl3d

import com.example.vehicle.DiagnosticCenter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GpuRenderCapabilities(
    val probed: Boolean = false,
    val vendor: String = "",
    val renderer: String = "",
    val version: String = "",
    val shadingLanguageVersion: String = "",
    val esMajorVersion: Int = 2,
    val maxVertexUniformVectors: Int = 128,
    val maxTextureSize: Int = 2048,
    val glbLoaded: Boolean = false,
    val glbNodeCount: Int = 0,
    val glbJointCount: Int = 0,
    val glbMaterialCount: Int = 0,
    val glbImageCount: Int = 0,
    val glbAnimationCount: Int = 0,
    val usingFallbackCanvas: Boolean = false,
    val fallbackReason: String? = null
) {
    val shortBadgeText: String
        get() = when {
            usingFallbackCanvas -> "Canvas Fallback"
            probed && glbLoaded -> "GLB 3D • ES $esMajorVersion.0"
            glbLoaded -> "GLB 3D"
            else -> "3D Loading..."
        }
}

object GlGpuCapabilityProbe {
    private val _state = MutableStateFlow(GpuRenderCapabilities())
    val state: StateFlow<GpuRenderCapabilities> = _state.asStateFlow()

    fun reportGlContextReady(
        vendor: String,
        renderer: String,
        version: String,
        shadingLanguageVersion: String,
        maxVertexUniformVectors: Int,
        maxTextureSize: Int,
        diagnostics: DiagnosticCenter? = null
    ) {
        val esMajor = parseEsMajorVersion(version)
        _state.value = _state.value.copy(
            probed = true,
            vendor = vendor,
            renderer = renderer,
            version = version,
            shadingLanguageVersion = shadingLanguageVersion,
            esMajorVersion = esMajor,
            maxVertexUniformVectors = maxVertexUniformVectors,
            maxTextureSize = maxTextureSize,
            usingFallbackCanvas = false,
            fallbackReason = null
        )
        diagnostics?.log(
            component = "VehicleGL3D",
            level = "INFO",
            message = "GPU ready: vendor=$vendor renderer=$renderer version=$version glsl=$shadingLanguageVersion maxVertUniformVecs=$maxVertexUniformVectors maxTex=$maxTextureSize"
        )
    }

    fun reportGlbLoaded(
        asset: GlbVehicleAsset,
        diagnostics: DiagnosticCenter? = null
    ) {
        _state.value = _state.value.copy(
            glbLoaded = true,
            glbNodeCount = asset.nodes.size,
            glbJointCount = asset.skinJoints.size,
            glbMaterialCount = asset.materials.size,
            glbImageCount = asset.images.size,
            glbAnimationCount = asset.animations.size
        )
        diagnostics?.log(
            component = "VehicleGL3D",
            level = "INFO",
            message = "Loaded GLB: nodes=${asset.nodes.size}, meshes=${asset.meshes.size}, joints=${asset.skinJoints.size}, materials=${asset.materials.size}, images=${asset.images.size}, clips=${asset.animations.size}"
        )
    }

    fun reportFallback(reason: String, diagnostics: DiagnosticCenter? = null) {
        _state.value = _state.value.copy(
            usingFallbackCanvas = true,
            fallbackReason = reason
        )
        diagnostics?.log(
            component = "VehicleGL3D",
            level = "WARN",
            message = "Switching 3D vehicle viewport to Canvas fallback: $reason"
        )
    }

    internal fun parseEsMajorVersion(versionString: String): Int {
        val regex = Regex("""OpenGL ES(?:-CM)?\s+(\d+)""")
        val match = regex.find(versionString)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 2
    }
}
