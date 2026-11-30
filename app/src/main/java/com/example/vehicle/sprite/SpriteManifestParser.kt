package com.example.vehicle.sprite

import android.content.Context
import org.json.JSONObject

enum class SpriteComponentId(val key: String) {
    DOOR_DSIDE_F("door_dside_f"),
    DOOR_DSIDE_R("door_dside_r"),
    DOOR_PSIDE_F("door_pside_f"),
    DOOR_PSIDE_R("door_pside_r"),
    BONNET("bonnet"),
    BOOT("boot");

    companion object {
        fun fromKey(key: String): SpriteComponentId? = entries.firstOrNull { it.key == key }
    }
}

enum class SpriteLampKey(val key: String, val isBootMounted: Boolean = false) {
    HEAD("head"),
    IND_L("indL"),
    IND_R("indR"),
    TAIL_BODY("tail_body"),
    TAIL_BOOT("tail_boot", isBootMounted = true),
    REV("rev", isBootMounted = true),
    BRAKE3("brake3", isBootMounted = true);

    companion object {
        fun fromKey(key: String): SpriteLampKey? = entries.firstOrNull { it.key == key }
    }
}

enum class GroundPoolKey(val key: String) {
    HEAD_LOW("head_low"),
    HEAD_HIGH("head_high"),
    TAIL("tail"),
    BRAKE("brake"),
    REV("rev"),
    IND_L("indL"),
    IND_R("indR");

    companion object {
        fun fromKey(key: String): GroundPoolKey? = entries.firstOrNull { it.key == key }
    }
}

data class SpriteLayerSpec(
    val assetPath: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int
)

data class SpritePatchStepSpec(
    val step: Int,
    val layer: SpriteLayerSpec,
    val bootLamps: Map<SpriteLampKey, SpriteLayerSpec> = emptyMap()
)

data class GroundSpec(
    val textures: Map<GroundPoolKey, String>,
    val textureWidth: Int,
    val textureHeight: Int,
    val matrices: List<FloatArray>
)

data class VehicleSpriteManifest(
    val frameWidth: Int,
    val frameHeight: Int,
    val orbitStepDeg: Float,
    val orbitAssetPaths: List<String>,
    val layersByFrame: Map<Int, Map<SpriteLampKey, SpriteLayerSpec>>,
    val patchesByFrame: Map<Int, Map<SpriteComponentId, Map<Int, SpritePatchStepSpec>>>,
    val ground: GroundSpec
)

object SpriteManifestParser {
    const val ASSET_BASE_DIR = "vehicle/quick_pack_3/"
    const val MANIFEST_ASSET_PATH = "${ASSET_BASE_DIR}sprites_manifest.json"

    @Volatile
    private var cachedManifest: VehicleSpriteManifest? = null

    fun peekCached(): VehicleSpriteManifest? = cachedManifest

    fun loadFromAssets(context: Context): VehicleSpriteManifest {
        cachedManifest?.let { return it }
        synchronized(this) {
            cachedManifest?.let { return it }
            val raw = context.assets.open(MANIFEST_ASSET_PATH).use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            }
            return parseJson(raw).also { cachedManifest = it }
        }
    }

    fun parseJson(jsonText: String): VehicleSpriteManifest {
        val root = JSONObject(jsonText)
        val frameArr = root.getJSONArray("frame_size")
        val frameW = frameArr.getInt(0)
        val frameH = frameArr.getInt(1)
        val orbitStepDeg = root.optDouble("orbit_step_deg", 7.5).toFloat()

        val orbitArr = root.getJSONArray("orbit")
        val orbitPaths = ArrayList<String>(orbitArr.length())
        for (i in 0 until orbitArr.length()) {
            orbitPaths.add(normalizeAssetPath(orbitArr.getString(i)))
        }

        val layersByFrame = HashMap<Int, Map<SpriteLampKey, SpriteLayerSpec>>()
        val layersRoot = root.optJSONObject("layers")
        if (layersRoot != null) {
            val frameKeys = layersRoot.keys()
            while (frameKeys.hasNext()) {
                val frameKey = frameKeys.next()
                val frameIdx = frameKey.toIntOrNull() ?: continue
                val frameLayersObj = layersRoot.getJSONObject(frameKey)
                val map = HashMap<SpriteLampKey, SpriteLayerSpec>()
                val lampKeys = frameLayersObj.keys()
                while (lampKeys.hasNext()) {
                    val lk = lampKeys.next()
                    val lampEnum = SpriteLampKey.fromKey(lk) ?: continue
                    map[lampEnum] = parseLayer(frameLayersObj.getJSONObject(lk))
                }
                layersByFrame[frameIdx] = map
            }
        }

        val patchesByFrame = HashMap<Int, Map<SpriteComponentId, Map<Int, SpritePatchStepSpec>>>()
        val patchesRoot = root.optJSONObject("patches")
        if (patchesRoot != null) {
            val frameKeys = patchesRoot.keys()
            while (frameKeys.hasNext()) {
                val frameKey = frameKeys.next()
                val frameIdx = frameKey.toIntOrNull() ?: continue
                val framePatchesObj = patchesRoot.getJSONObject(frameKey)
                val compMap = HashMap<SpriteComponentId, Map<Int, SpritePatchStepSpec>>()
                val compKeys = framePatchesObj.keys()
                while (compKeys.hasNext()) {
                    val compKey = compKeys.next()
                    val compId = SpriteComponentId.fromKey(compKey) ?: continue
                    val stepsObj = framePatchesObj.getJSONObject(compKey)
                    val stepMap = HashMap<Int, SpritePatchStepSpec>()
                    val stepKeys = stepsObj.keys()
                    while (stepKeys.hasNext()) {
                        val stepKey = stepKeys.next()
                        val stepNum = stepKey.toIntOrNull() ?: continue
                        val stepObj = stepsObj.getJSONObject(stepKey)
                        val baseLayer = parseLayer(stepObj)
                        val bootLamps = HashMap<SpriteLampKey, SpriteLayerSpec>()
                        val nestedLamps = stepObj.optJSONObject("lamps")
                        if (nestedLamps != null) {
                            val blKeys = nestedLamps.keys()
                            while (blKeys.hasNext()) {
                                val blKey = blKeys.next()
                                val blEnum = SpriteLampKey.fromKey(blKey) ?: continue
                                bootLamps[blEnum] = parseLayer(nestedLamps.getJSONObject(blKey))
                            }
                        }
                        stepMap[stepNum] = SpritePatchStepSpec(
                            step = stepNum,
                            layer = baseLayer,
                            bootLamps = bootLamps
                        )
                    }
                    compMap[compId] = stepMap
                }
                patchesByFrame[frameIdx] = compMap
            }
        }

        val groundObj = root.getJSONObject("ground")
        val texturesObj = groundObj.getJSONObject("textures")
        val textures = HashMap<GroundPoolKey, String>()
        val texKeys = texturesObj.keys()
        while (texKeys.hasNext()) {
            val tk = texKeys.next()
            val gKey = GroundPoolKey.fromKey(tk) ?: continue
            textures[gKey] = normalizeAssetPath(texturesObj.getString(tk))
        }
        val texSizeArr = groundObj.getJSONArray("texture_size")
        val texW = texSizeArr.getInt(0)
        val texH = texSizeArr.getInt(1)
        val matricesArr = groundObj.getJSONArray("matrices")
        val matrices = ArrayList<FloatArray>(matricesArr.length())
        for (i in 0 until matricesArr.length()) {
            val row = matricesArr.getJSONArray(i)
            val m = FloatArray(6)
            for (c in 0 until 6) {
                m[c] = row.getDouble(c).toFloat()
            }
            matrices.add(m)
        }

        return VehicleSpriteManifest(
            frameWidth = frameW,
            frameHeight = frameH,
            orbitStepDeg = orbitStepDeg,
            orbitAssetPaths = orbitPaths,
            layersByFrame = layersByFrame,
            patchesByFrame = patchesByFrame,
            ground = GroundSpec(
                textures = textures,
                textureWidth = texW,
                textureHeight = texH,
                matrices = matrices
            )
        )
    }

    private fun parseLayer(obj: JSONObject): SpriteLayerSpec {
        return SpriteLayerSpec(
            assetPath = normalizeAssetPath(obj.getString("file")),
            x = obj.getInt("x"),
            y = obj.getInt("y"),
            w = obj.getInt("w"),
            h = obj.getInt("h")
        )
    }

    private fun normalizeAssetPath(rel: String): String {
        val clean = rel.trimStart('/')
        return if (clean.startsWith(ASSET_BASE_DIR)) clean else "$ASSET_BASE_DIR$clean"
    }
}
