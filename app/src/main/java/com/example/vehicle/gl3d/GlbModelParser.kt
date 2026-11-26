package com.example.vehicle.gl3d

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

enum class GlbAlphaMode {
    OPAQUE,
    MASK,
    BLEND
}

enum class LampGroupId(val shaderId: Float) {
    NONE(0f),
    HEADLIGHT(1f),
    LEFT_INDICATOR(2f),
    RIGHT_INDICATOR(3f),
    TAILLIGHT(4f),
    BRAKE_HIGH_MOUNT(5f),
    REVERSE_LIGHT(6f);
}

data class GlbNode(
    val index: Int,
    val name: String,
    val parentIndex: Int, // -1 if root
    val meshIndex: Int,   // -1 if none
    val skinIndex: Int,   // -1 if none
    val restTranslation: FloatArray, // len 3
    val restRotation: FloatArray,    // len 4 (x, y, z, w)
    val restScale: FloatArray        // len 3
)

data class GlbMaterial(
    val index: Int,
    val name: String,
    val alphaMode: GlbAlphaMode,
    val alphaCutoff: Float,
    val doubleSided: Boolean,
    val baseColorFactor: FloatArray, // len 4
    val baseColorImageIndex: Int,    // -1 if none
    val metallicFactor: Float,
    val roughnessFactor: Float,
    val emissiveFactor: FloatArray   // len 3
)

data class GlbEmbeddedImage(
    val index: Int,
    val name: String,
    val mimeType: String,
    val encodedBytes: ByteArray
)

data class GlbPrimitive(
    val meshIndex: Int,
    val primitiveIndex: Int,
    val materialIndex: Int,
    val vertexCount: Int,
    val positions: FloatArray,      // vertexCount * 3
    val normals: FloatArray,        // vertexCount * 3
    val texCoords0: FloatArray,     // vertexCount * 2
    val colors0: FloatArray,        // vertexCount * 4
    val joints0: IntArray?,         // vertexCount * 4 (skinned mesh only)
    val weights0: FloatArray?,      // vertexCount * 4 (skinned mesh only)
    val lampGroupIds: FloatArray,   // vertexCount (precomputed from dominant joint + primitive)
    val indices: IntArray           // raw GLB indices (supports 8/16/32-bit cleanly)
)

data class GlbMesh(
    val index: Int,
    val name: String,
    val primitives: List<GlbPrimitive>
)

data class GlbAnimationChannel(
    val targetNodeIndex: Int,
    val targetNodeName: String,
    val path: String,          // "rotation", "translation", "scale"
    val interpolation: String, // "LINEAR", "STEP", "CUBICSPLINE"
    val times: FloatArray,
    val values: FloatArray     // stride = 4 for rotation, 3 for T/S
) {
    val durationSec: Float
        get() = if (times.isNotEmpty()) times[times.size - 1] else 0f
}

data class GlbAnimationClip(
    val name: String,
    val channels: List<GlbAnimationChannel>,
    val durationSec: Float
)

data class VehicleControlMap(
    val assetName: String,
    val modelFile: String,
    val skeletonJoints: Int,
    val animations: List<String>,
    val bonesByIndex: Map<Int, String>,
    val nodesByName: Map<String, Int>,
    val finishGroupMaterials: Map<String, Int>
)

data class GlbVehicleAsset(
    val nodes: List<GlbNode>,
    val nodeIndexByName: Map<String, Int>,
    val topologicalOrder: IntArray,
    val skinnedMeshNodeIndex: Int,
    val skinJoints: IntArray,         // len 58 -> node index
    val inverseBindMatrices: FloatArray, // 58 * 16 column-major
    val meshes: List<GlbMesh>,
    val materials: List<GlbMaterial>,
    val images: List<GlbEmbeddedImage>,
    val animations: List<GlbAnimationClip>,
    val animationsByName: Map<String, GlbAnimationClip>,
    val controlMap: VehicleControlMap? = null
) {
    val wheelInstanceNodes: List<Int> by lazy {
        listOfNotNull(
            nodeIndexByName["wheel_lf_full_detail_mesh"] ?: nodeIndexByName["wheel_lf_mesh_instance"],
            nodeIndexByName["wheel_rf_full_detail_mesh"] ?: nodeIndexByName["wheel_rf_mesh_instance"],
            nodeIndexByName["wheel_lr_full_detail_mesh"] ?: nodeIndexByName["wheel_lr_mesh_instance"],
            nodeIndexByName["wheel_rr_full_detail_mesh"] ?: nodeIndexByName["wheel_rr_mesh_instance"]
        )
    }
}

object GlbModelParser {
    const val ASSET_PATH = "vehicle/Quick_White_Black_Saipa_Refined.glb"
    const val CONTROL_MAP_ASSET_PATH = "vehicle/Quick_White_Black_Saipa_Refined_Control_Map.json"
    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942  // "BIN\0"

    private val loadMutex = Mutex()
    @Volatile
    private var cachedAsset: GlbVehicleAsset? = null

    fun peekCached(): GlbVehicleAsset? = cachedAsset

    fun peekLightweightCached(): GlbLightweightScene? {
        val asset = cachedAsset ?: return null
        return GlbLightweightScene.getOrBuild(asset)
    }

    suspend fun loadFromAssets(context: Context): GlbVehicleAsset = loadMutex.withLock {
        cachedAsset?.let { return it }
        return withContext(Dispatchers.IO) {
            val bytes = context.assets.open(ASSET_PATH).use { readAllBytesCompat(it) }
            val controlMap = runCatching {
                context.assets.open(CONTROL_MAP_ASSET_PATH).use { stream ->
                    parseControlMapJson(stream.readBytes().toString(Charsets.UTF_8))
                }
            }.getOrNull()
            val parsed = parseBytes(bytes, controlMap)
            cachedAsset = parsed
            GlbLightweightScene.getOrBuild(parsed)
            parsed
        }
    }

    suspend fun loadLightweightFromAssets(context: Context): GlbLightweightScene {
        val asset = loadFromAssets(context)
        return withContext(Dispatchers.Default) {
            GlbLightweightScene.getOrBuild(asset)
        }
    }

    fun parseControlMapJson(jsonText: String): VehicleControlMap {
        val obj = JSONObject(jsonText)
        val preserved = obj.optJSONObject("preserved") ?: JSONObject()
        val animArr = obj.optJSONArray("animations") ?: JSONArray()
        val anims = List(animArr.length()) { i -> animArr.getString(i) }

        val bonesObj = obj.optJSONObject("bones") ?: JSONObject()
        val bonesMap = LinkedHashMap<Int, String>(bonesObj.length())
        val boneKeys = bonesObj.keys()
        while (boneKeys.hasNext()) {
            val k = boneKeys.next()
            k.toIntOrNull()?.let { idx -> bonesMap[idx] = bonesObj.getString(k) }
        }

        val nodesObj = obj.optJSONObject("nodes") ?: JSONObject()
        val nodesMap = LinkedHashMap<String, Int>(nodesObj.length())
        val nodeKeys = nodesObj.keys()
        while (nodeKeys.hasNext()) {
            val k = nodeKeys.next()
            nodesMap[k] = nodesObj.getInt(k)
        }

        val finishObj = obj.optJSONObject("finish_groups") ?: JSONObject()
        val finishMap = LinkedHashMap<String, Int>(finishObj.length())
        val fKeys = finishObj.keys()
        while (fKeys.hasNext()) {
            val k = fKeys.next()
            val gObj = finishObj.optJSONObject(k) ?: continue
            finishMap[k] = gObj.optInt("material", -1)
        }

        return VehicleControlMap(
            assetName = obj.optString("asset", ""),
            modelFile = obj.optString("model_file", ""),
            skeletonJoints = preserved.optInt("skeleton_joints", 58),
            animations = anims,
            bonesByIndex = bonesMap,
            nodesByName = nodesMap,
            finishGroupMaterials = finishMap
        )
    }

    fun parseStream(input: InputStream, controlMap: VehicleControlMap? = null): GlbVehicleAsset {
        return parseBytes(readAllBytesCompat(input), controlMap)
    }

    fun parseBytes(glbBytes: ByteArray, controlMap: VehicleControlMap? = null): GlbVehicleAsset {
        require(glbBytes.size >= 20) { "GLB file too small (${glbBytes.size} bytes)" }
        val bb = ByteBuffer.wrap(glbBytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = bb.int
        val version = bb.int
        val totalLength = bb.int
        require(magic == GLB_MAGIC) { "Invalid GLB magic header: 0x${magic.toString(16)}" }
        require(version == 2) { "Unsupported GLB version: $version" }
        require(totalLength <= glbBytes.size) { "Truncated GLB file: expected $totalLength bytes, got ${glbBytes.size}" }

        var jsonText: String? = null
        var binChunk: ByteArray? = null

        while (bb.remaining() >= 8) {
            val chunkLen = bb.int
            val chunkType = bb.int
            require(chunkLen >= 0 && chunkLen <= bb.remaining()) { "Invalid GLB chunk length: $chunkLen" }
            val chunkBytes = ByteArray(chunkLen)
            bb.get(chunkBytes)
            when (chunkType) {
                CHUNK_JSON -> jsonText = String(chunkBytes, Charsets.UTF_8)
                CHUNK_BIN -> binChunk = chunkBytes
            }
        }

        val root = JSONObject(requireNotNull(jsonText) { "Missing JSON chunk in GLB" })
        val bin = requireNotNull(binChunk) { "Missing BIN chunk in GLB" }
        return parseGltfJson(root, bin, controlMap)
    }

    private fun parseGltfJson(
        root: JSONObject,
        bin: ByteArray,
        controlMap: VehicleControlMap?
    ): GlbVehicleAsset {
        val bufferViews = root.getJSONArray("bufferViews")
        val accessors = root.getJSONArray("accessors")
        val nodesArr = root.getJSONArray("nodes")
        val meshesArr = root.getJSONArray("meshes")
        val skinsArr = root.getJSONArray("skins")
        val materialsArr = root.optJSONArray("materials") ?: JSONArray()
        val texturesArr = root.optJSONArray("textures") ?: JSONArray()
        val imagesArr = root.optJSONArray("images") ?: JSONArray()
        val animationsArr = root.optJSONArray("animations") ?: JSONArray()

        // 1. Parent lookup
        val nodeCount = nodesArr.length()
        val parentOf = IntArray(nodeCount) { -1 }
        for (i in 0 until nodeCount) {
            val children = nodesArr.getJSONObject(i).optJSONArray("children") ?: continue
            for (c in 0 until children.length()) {
                val childIdx = children.getInt(c)
                if (childIdx in 0 until nodeCount) {
                    parentOf[childIdx] = i
                }
            }
        }

        // 2. Parse nodes
        val nodes = ArrayList<GlbNode>(nodeCount)
        val nodeIndexByName = LinkedHashMap<String, Int>(nodeCount)
        var skinnedMeshNodeIndex = -1
        for (i in 0 until nodeCount) {
            val obj = nodesArr.getJSONObject(i)
            val name = obj.optString("name", "node_$i")
            val meshIdx = if (obj.has("mesh")) obj.getInt("mesh") else -1
            val skinIdx = if (obj.has("skin")) obj.getInt("skin") else -1
            if (skinIdx >= 0 && meshIdx >= 0 && skinnedMeshNodeIndex < 0) {
                skinnedMeshNodeIndex = i
            }
            val tArr = obj.optJSONArray("translation")
            val rArr = obj.optJSONArray("rotation")
            val sArr = obj.optJSONArray("scale")
            val t = if (tArr != null) floatArrayOf(
                tArr.getDouble(0).toFloat(), tArr.getDouble(1).toFloat(), tArr.getDouble(2).toFloat()
            ) else floatArrayOf(0f, 0f, 0f)
            val r = if (rArr != null) floatArrayOf(
                rArr.getDouble(0).toFloat(), rArr.getDouble(1).toFloat(), rArr.getDouble(2).toFloat(), rArr.getDouble(3).toFloat()
            ) else floatArrayOf(0f, 0f, 0f, 1f)
            val s = if (sArr != null) floatArrayOf(
                sArr.getDouble(0).toFloat(), sArr.getDouble(1).toFloat(), sArr.getDouble(2).toFloat()
            ) else floatArrayOf(1f, 1f, 1f)
            nodes.add(
                GlbNode(
                    index = i,
                    name = name,
                    parentIndex = parentOf[i],
                    meshIndex = meshIdx,
                    skinIndex = skinIdx,
                    restTranslation = t,
                    restRotation = r,
                    restScale = s
                )
            )
            nodeIndexByName[name] = i
        }
        val topologicalOrder = computeTopologicalOrder(nodes)

        // 3. Parse skin 0 (preserve exact joint ordering and inverseBindMatrices!)
        require(skinsArr.length() >= 1) { "Expected at least 1 skin in GLB" }
        val skinObj = skinsArr.getJSONObject(0)
        val jointsJson = skinObj.getJSONArray("joints")
        val skinJoints = IntArray(jointsJson.length()) { idx -> jointsJson.getInt(idx) }
        val jointNames = Array(skinJoints.size) { j -> nodes[skinJoints[j]].name }
        val ibmAccessorIdx = skinObj.getInt("inverseBindMatrices")
        val ibmFloats = readAccessorFloats(accessors, bufferViews, bin, ibmAccessorIdx, expectedComponents = 16)

        // 4. Parse embedded images
        val images = ArrayList<GlbEmbeddedImage>(imagesArr.length())
        for (i in 0 until imagesArr.length()) {
            val imgObj = imagesArr.getJSONObject(i)
            val bvIdx = imgObj.getInt("bufferView")
            val bv = bufferViews.getJSONObject(bvIdx)
            val offset = bv.optInt("byteOffset", 0)
            val len = bv.getInt("byteLength")
            val bytes = bin.copyOfRange(offset, offset + len)
            images.add(
                GlbEmbeddedImage(
                    index = i,
                    name = imgObj.optString("name", "image_$i"),
                    mimeType = imgObj.optString("mimeType", "image/png"),
                    encodedBytes = bytes
                )
            )
        }

        // 5. Parse materials
        val materials = ArrayList<GlbMaterial>(materialsArr.length())
        for (i in 0 until materialsArr.length()) {
            val matObj = materialsArr.getJSONObject(i)
            val pbr = matObj.optJSONObject("pbrMetallicRoughness") ?: JSONObject()
            val baseFactorArr = pbr.optJSONArray("baseColorFactor")
            val baseCol = if (baseFactorArr != null && baseFactorArr.length() >= 4) {
                floatArrayOf(
                    baseFactorArr.getDouble(0).toFloat(),
                    baseFactorArr.getDouble(1).toFloat(),
                    baseFactorArr.getDouble(2).toFloat(),
                    baseFactorArr.getDouble(3).toFloat()
                )
            } else {
                floatArrayOf(1f, 1f, 1f, 1f)
            }
            val texIndex = pbr.optJSONObject("baseColorTexture")?.optInt("index", -1) ?: -1
            val imageIdx = if (texIndex in 0 until texturesArr.length()) {
                texturesArr.getJSONObject(texIndex).optInt("source", -1)
            } else -1
            val emissiveArr = matObj.optJSONArray("emissiveFactor")
            val emissive = if (emissiveArr != null && emissiveArr.length() >= 3) {
                floatArrayOf(
                    emissiveArr.getDouble(0).toFloat(),
                    emissiveArr.getDouble(1).toFloat(),
                    emissiveArr.getDouble(2).toFloat()
                )
            } else floatArrayOf(0f, 0f, 0f)
            val alphaMode = when (matObj.optString("alphaMode", "OPAQUE")) {
                "BLEND" -> GlbAlphaMode.BLEND
                "MASK" -> GlbAlphaMode.MASK
                else -> GlbAlphaMode.OPAQUE
            }
            materials.add(
                GlbMaterial(
                    index = i,
                    name = matObj.optString("name", "mat_$i"),
                    alphaMode = alphaMode,
                    alphaCutoff = matObj.optDouble("alphaCutoff", 0.5).toFloat(),
                    doubleSided = matObj.optBoolean("doubleSided", false),
                    baseColorFactor = baseCol,
                    baseColorImageIndex = imageIdx,
                    metallicFactor = pbr.optDouble("metallicFactor", 1.0).toFloat(),
                    roughnessFactor = pbr.optDouble("roughnessFactor", 1.0).toFloat(),
                    emissiveFactor = emissive
                )
            )
        }

        // 6. Parse meshes & primitives cleanly without altering JOINTS_0 / WEIGHTS_0
        val meshes = ArrayList<GlbMesh>(meshesArr.length())
        for (mi in 0 until meshesArr.length()) {
            val meshObj = meshesArr.getJSONObject(mi)
            val primsArr = meshObj.getJSONArray("primitives")
            val primList = ArrayList<GlbPrimitive>(primsArr.length())
            for (pi in 0 until primsArr.length()) {
                val pObj = primsArr.getJSONObject(pi)
                val attrs = pObj.getJSONObject("attributes")
                val matIndex = pObj.optInt("material", 0)
                val posAccIdx = attrs.getInt("POSITION")
                val vCount = accessors.getJSONObject(posAccIdx).getInt("count")

                val positions = readAccessorFloats(accessors, bufferViews, bin, posAccIdx, 3)
                val normals = if (attrs.has("NORMAL")) {
                    readAccessorFloats(accessors, bufferViews, bin, attrs.getInt("NORMAL"), 3)
                } else {
                    FloatArray(vCount * 3) { idx -> if (idx % 3 == 1) 1f else 0f }
                }
                val uv0 = if (attrs.has("TEXCOORD_0")) {
                    readAccessorFloats(accessors, bufferViews, bin, attrs.getInt("TEXCOORD_0"), 2)
                } else {
                    FloatArray(vCount * 2)
                }
                val color0 = if (attrs.has("COLOR_0")) {
                    readColorAccessorNormalized(accessors, bufferViews, bin, attrs.getInt("COLOR_0"), vCount)
                } else {
                    FloatArray(vCount * 4) { 1f }
                }
                val joints0 = if (attrs.has("JOINTS_0")) {
                    readJointsAccessor(accessors, bufferViews, bin, attrs.getInt("JOINTS_0"), vCount)
                } else null
                val weights0 = if (attrs.has("WEIGHTS_0")) {
                    readNormalizedVec4Accessor(accessors, bufferViews, bin, attrs.getInt("WEIGHTS_0"), vCount)
                } else null
                val indices = readIndicesInt(accessors, bufferViews, bin, pObj.getInt("indices"))

                val lampGroups = computeLampGroupsForPrimitive(
                    matName = materials.getOrNull(matIndex)?.name ?: "",
                    vertexCount = vCount,
                    positions = positions,
                    joints0 = joints0,
                    weights0 = weights0,
                    jointNames = jointNames
                )

                primList.add(
                    GlbPrimitive(
                        meshIndex = mi,
                        primitiveIndex = pi,
                        materialIndex = matIndex,
                        vertexCount = vCount,
                        positions = positions,
                        normals = normals,
                        texCoords0 = uv0,
                        colors0 = color0,
                        joints0 = joints0,
                        weights0 = weights0,
                        lampGroupIds = lampGroups,
                        indices = indices
                    )
                )
            }
            meshes.add(GlbMesh(mi, meshObj.optString("name", "mesh_$mi"), primList))
        }

        // 7. Parse all animation clips
        val clips = ArrayList<GlbAnimationClip>(animationsArr.length())
        val clipsByName = LinkedHashMap<String, GlbAnimationClip>(animationsArr.length())
        for (ai in 0 until animationsArr.length()) {
            val aObj = animationsArr.getJSONObject(ai)
            val clipName = aObj.optString("name", "clip_$ai")
            val samplersArr = aObj.getJSONArray("samplers")
            val channelsArr = aObj.getJSONArray("channels")
            val channels = ArrayList<GlbAnimationChannel>(channelsArr.length())
            var maxDur = 0f
            for (ci in 0 until channelsArr.length()) {
                val cObj = channelsArr.getJSONObject(ci)
                val samplerIdx = cObj.getInt("sampler")
                val targetObj = cObj.getJSONObject("target")
                val targetNode = targetObj.getInt("node")
                val path = targetObj.getString("path")
                val samplerObj = samplersArr.getJSONObject(samplerIdx)
                val inputAcc = samplerObj.getInt("input")
                val outputAcc = samplerObj.getInt("output")
                val interp = samplerObj.optString("interpolation", "LINEAR")
                val times = readAccessorFloats(accessors, bufferViews, bin, inputAcc, 1)
                val compCount = if (path == "rotation") 4 else 3
                val values = readAccessorFloats(accessors, bufferViews, bin, outputAcc, compCount)
                val ch = GlbAnimationChannel(
                    targetNodeIndex = targetNode,
                    targetNodeName = nodes.getOrNull(targetNode)?.name ?: "node_$targetNode",
                    path = path,
                    interpolation = interp,
                    times = times,
                    values = values
                )
                maxDur = max(maxDur, ch.durationSec)
                channels.add(ch)
            }
            val clip = GlbAnimationClip(clipName, channels, maxDur)
            clips.add(clip)
            clipsByName[clipName] = clip
        }

        return GlbVehicleAsset(
            nodes = nodes,
            nodeIndexByName = nodeIndexByName,
            topologicalOrder = topologicalOrder,
            skinnedMeshNodeIndex = skinnedMeshNodeIndex,
            skinJoints = skinJoints,
            inverseBindMatrices = ibmFloats,
            meshes = meshes,
            materials = materials,
            images = images,
            animations = clips,
            animationsByName = clipsByName,
            controlMap = controlMap
        )
    }

    private fun computeLampGroupsForPrimitive(
        matName: String,
        vertexCount: Int,
        positions: FloatArray,
        joints0: IntArray?,
        weights0: FloatArray?,
        jointNames: Array<String>
    ): FloatArray {
        val out = FloatArray(vertexCount)
        if (joints0 == null || weights0 == null) return out
        val isAmberLens = matName.contains("Amber", ignoreCase = true) || matName == "YFT_Shader_6_yellow"
        val isRedLens = matName.contains("Red Tail", ignoreCase = true) || matName == "YFT_Shader_7_red"
        val isReverseLens = matName.contains("Reverse", ignoreCase = true)
        val isHeadlampLens = matName.contains("Headlamp", ignoreCase = true)
        val isGlass = matName.contains("Glass", ignoreCase = true)
        val isLegacyLens = matName == "YFT_Shader_5_Lens" ||
            matName == "YFT_Shader_14_glassqrx" ||
            matName == "YFT_Shader_15_lighttqrx"
        if (!isAmberLens && !isRedLens && !isReverseLens && !isHeadlampLens && !isGlass && !isLegacyLens) {
            return out
        }

        for (v in 0 until vertexCount) {
            val base = v * 4
            var bestK = 0
            var bestW = weights0[base]
            for (k in 1..3) {
                val w = weights0[base + k]
                if (w > bestW) {
                    bestW = w
                    bestK = k
                }
            }
            val jIdx = joints0[base + bestK].coerceIn(0, jointNames.lastIndex)
            val jName = jointNames[jIdx]
            out[v] = when (jName) {
                "headlight_l", "headlight_r" -> LampGroupId.HEADLIGHT.shaderId
                "indicator_lf", "indicator_lr" -> LampGroupId.LEFT_INDICATOR.shaderId
                "indicator_rf", "indicator_rr" -> LampGroupId.RIGHT_INDICATOR.shaderId
                "taillight_l", "taillight_r" -> LampGroupId.TAILLIGHT.shaderId
                "brakelight_m" -> LampGroupId.BRAKE_HIGH_MOUNT.shaderId
                "reversinglight_l", "reversinglight_r" -> LampGroupId.REVERSE_LIGHT.shaderId
                "chassis", "bodyshell" -> if (isAmberLens) {
                    // Front-fender amber side repeaters weighted to chassis: separate left vs right by X coordinate
                    if (positions[v * 3] < 0f) LampGroupId.LEFT_INDICATOR.shaderId else LampGroupId.RIGHT_INDICATOR.shaderId
                } else LampGroupId.NONE.shaderId
                else -> when {
                    isReverseLens -> LampGroupId.REVERSE_LIGHT.shaderId
                    isHeadlampLens -> LampGroupId.HEADLIGHT.shaderId
                    isRedLens -> LampGroupId.TAILLIGHT.shaderId
                    else -> LampGroupId.NONE.shaderId
                }
            }
        }
        return out
    }

    private fun computeTopologicalOrder(nodes: List<GlbNode>): IntArray {
        val visited = BooleanArray(nodes.size)
        val order = IntArray(nodes.size)
        var cursor = 0

        fun visit(idx: Int) {
            if (idx !in nodes.indices || visited[idx]) return
            val p = nodes[idx].parentIndex
            if (p in nodes.indices && !visited[p]) visit(p)
            if (!visited[idx]) {
                visited[idx] = true
                order[cursor++] = idx
            }
        }
        for (i in nodes.indices) visit(i)
        return order
    }

    private fun readAccessorFloats(
        accessors: JSONArray,
        bufferViews: JSONArray,
        bin: ByteArray,
        accessorIndex: Int,
        expectedComponents: Int
    ): FloatArray {
        val acc = accessors.getJSONObject(accessorIndex)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = acc.getInt("count")
        val compType = acc.getInt("componentType")
        require(compType == 5126) { "Expected FLOAT accessor at index $accessorIndex, got $compType" }
        val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val defaultStride = expectedComponents * 4
        val stride = bv.optInt("byteStride", defaultStride)
        val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(count * expectedComponents)
        for (i in 0 until count) {
            val basePos = offset + i * stride
            val outBase = i * expectedComponents
            for (c in 0 until expectedComponents) {
                out[outBase + c] = bb.getFloat(basePos + c * 4)
            }
        }
        return out
    }

    private fun readColorAccessorNormalized(
        accessors: JSONArray,
        bufferViews: JSONArray,
        bin: ByteArray,
        accessorIndex: Int,
        expectedCount: Int
    ): FloatArray {
        val acc = accessors.getJSONObject(accessorIndex)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = min(expectedCount, acc.getInt("count"))
        val compType = acc.getInt("componentType")
        val type = acc.getString("type")
        val numComp = if (type == "VEC3") 3 else 4
        val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(expectedCount * 4) { 1f }
        when (compType) {
            5121 -> { // UNSIGNED_BYTE
                val stride = bv.optInt("byteStride", numComp)
                for (i in 0 until count) {
                    val p = offset + i * stride
                    val ob = i * 4
                    for (c in 0 until numComp) {
                        out[ob + c] = (bin[p + c].toInt() and 0xFF) / 255f
                    }
                }
            }
            5123 -> { // UNSIGNED_SHORT
                val stride = bv.optInt("byteStride", numComp * 2)
                for (i in 0 until count) {
                    val p = offset + i * stride
                    val ob = i * 4
                    for (c in 0 until numComp) {
                        out[ob + c] = (bb.getShort(p + c * 2).toInt() and 0xFFFF) / 65535f
                    }
                }
            }
            5126 -> { // FLOAT
                val stride = bv.optInt("byteStride", numComp * 4)
                for (i in 0 until count) {
                    val p = offset + i * stride
                    val ob = i * 4
                    for (c in 0 until numComp) {
                        out[ob + c] = bb.getFloat(p + c * 4)
                    }
                }
            }
        }
        return out
    }

    private fun readJointsAccessor(
        accessors: JSONArray,
        bufferViews: JSONArray,
        bin: ByteArray,
        accessorIndex: Int,
        expectedCount: Int
    ): IntArray {
        val acc = accessors.getJSONObject(accessorIndex)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = min(expectedCount, acc.getInt("count"))
        val compType = acc.getInt("componentType")
        val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        val out = IntArray(expectedCount * 4)
        when (compType) {
            5121 -> {
                val stride = bv.optInt("byteStride", 4)
                for (i in 0 until count) {
                    val p = offset + i * stride
                    val ob = i * 4
                    for (c in 0..3) out[ob + c] = bin[p + c].toInt() and 0xFF
                }
            }
            5123 -> {
                val stride = bv.optInt("byteStride", 8)
                for (i in 0 until count) {
                    val p = offset + i * stride
                    val ob = i * 4
                    for (c in 0..3) out[ob + c] = bb.getShort(p + c * 2).toInt() and 0xFFFF
                }
            }
        }
        return out
    }

    private fun readNormalizedVec4Accessor(
        accessors: JSONArray,
        bufferViews: JSONArray,
        bin: ByteArray,
        accessorIndex: Int,
        expectedCount: Int
    ): FloatArray {
        val acc = accessors.getJSONObject(accessorIndex)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = min(expectedCount, acc.getInt("count"))
        val compType = acc.getInt("componentType")
        val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(expectedCount * 4)
        when (compType) {
            5121 -> {
                val stride = bv.optInt("byteStride", 4)
                for (i in 0 until count) {
                    val p = offset + i * stride
                    val ob = i * 4
                    for (c in 0..3) out[ob + c] = (bin[p + c].toInt() and 0xFF) / 255f
                }
            }
            5123 -> {
                val stride = bv.optInt("byteStride", 8)
                for (i in 0 until count) {
                    val p = offset + i * stride
                    val ob = i * 4
                    for (c in 0..3) out[ob + c] = (bb.getShort(p + c * 2).toInt() and 0xFFFF) / 65535f
                }
            }
            5126 -> {
                val stride = bv.optInt("byteStride", 16)
                for (i in 0 until count) {
                    val p = offset + i * stride
                    val ob = i * 4
                    for (c in 0..3) out[ob + c] = bb.getFloat(p + c * 4)
                }
            }
        }
        return out
    }

    private fun readIndicesInt(
        accessors: JSONArray,
        bufferViews: JSONArray,
        bin: ByteArray,
        accessorIndex: Int
    ): IntArray {
        val acc = accessors.getJSONObject(accessorIndex)
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val count = acc.getInt("count")
        val compType = acc.getInt("componentType")
        val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        return when (compType) {
            5125 -> { // UNSIGNED_INT
                val stride = bv.optInt("byteStride", 4)
                IntArray(count) { i -> bb.getInt(offset + i * stride) }
            }
            5123 -> { // UNSIGNED_SHORT
                val stride = bv.optInt("byteStride", 2)
                IntArray(count) { i -> bb.getShort(offset + i * stride).toInt() and 0xFFFF }
            }
            5121 -> { // UNSIGNED_BYTE
                val stride = bv.optInt("byteStride", 1)
                IntArray(count) { i -> bin[offset + i * stride].toInt() and 0xFF }
            }
            else -> error("Unsupported index componentType=$compType")
        }
    }

    private fun readAllBytesCompat(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream(max(65536, input.available()))
        val buffer = ByteArray(16384)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
