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

enum class SpriteLampGroup(val key: String) {
    HEAD("head"),
    REAR("rear"),
    BRAKE3("brake3"),
    REV("rev"),
    IND_L("indL"),
    IND_R("indR");

    companion object {
        fun fromKey(key: String): SpriteLampGroup? = entries.firstOrNull { it.key == key }
    }
}

data class SpriteLayerSpec(
    val assetPath: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int
)

data class SpritePoseSpec(
    val poseDeg: Int,
    val orbitFrame: Int,
    val doors: Map<SpriteComponentId, Pair<SpriteLayerSpec, SpriteLayerSpec>>,
    val lamps: Map<SpriteLampGroup, SpriteLayerSpec>
)

data class VehicleSpriteManifest(
    val frameWidth: Int,
    val frameHeight: Int,
    val orbitAssetPaths: List<String>,
    val poses: Map<Int, SpritePoseSpec>
) {
    val supportedPosesSorted: List<Int> = poses.keys.sorted()
}

object SpriteManifestParser {
    const val ASSET_BASE_DIR = "vehicle/quick_pack/"
    const val MANIFEST_ASSET_PATH = "${ASSET_BASE_DIR}sprites_manifest.json"
    val SUPPORTED_POSES = intArrayOf(0, 45, 90, 135, 225, 270, 315)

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

        val orbitArr = root.getJSONArray("orbit")
        val orbitPaths = ArrayList<String>(orbitArr.length())
        for (i in 0 until orbitArr.length()) {
            orbitPaths.add(normalizeAssetPath(orbitArr.getString(i)))
        }

        val posesObj = root.getJSONObject("poses")
        val posesMap = HashMap<Int, SpritePoseSpec>()
        val poseKeys = posesObj.keys()
        while (poseKeys.hasNext()) {
            val poseKey = poseKeys.next()
            val poseDeg = poseKey.toInt()
            val poseJson = posesObj.getJSONObject(poseKey)
            val orbitFrame = poseJson.getInt("orbit_frame")

            val doorsMap = HashMap<SpriteComponentId, Pair<SpriteLayerSpec, SpriteLayerSpec>>()
            val doorsObj = poseJson.optJSONObject("doors")
            if (doorsObj != null) {
                val compKeys = doorsObj.keys()
                while (compKeys.hasNext()) {
                    val compKey = compKeys.next()
                    val compId = SpriteComponentId.fromKey(compKey) ?: continue
                    val stepsObj = doorsObj.getJSONObject(compKey)
                    val step1 = parseLayer(stepsObj.getJSONObject("1"))
                    val step2 = parseLayer(stepsObj.getJSONObject("2"))
                    doorsMap[compId] = step1 to step2
                }
            }

            val lampsMap = HashMap<SpriteLampGroup, SpriteLayerSpec>()
            val lampsObj = poseJson.optJSONObject("lamps")
            if (lampsObj != null) {
                val lampKeys = lampsObj.keys()
                while (lampKeys.hasNext()) {
                    val lampKey = lampKeys.next()
                    val group = SpriteLampGroup.fromKey(lampKey) ?: continue
                    lampsMap[group] = parseLayer(lampsObj.getJSONObject(lampKey))
                }
            }

            posesMap[poseDeg] = SpritePoseSpec(
                poseDeg = poseDeg,
                orbitFrame = orbitFrame,
                doors = doorsMap,
                lamps = lampsMap
            )
        }

        return VehicleSpriteManifest(
            frameWidth = frameW,
            frameHeight = frameH,
            orbitAssetPaths = orbitPaths,
            poses = posesMap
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
