package com.videosplitter.pro.data

import android.content.Context
import com.videosplitter.pro.splitter.NamingConfig
import com.videosplitter.pro.splitter.SocialPreset
import com.videosplitter.pro.splitter.SplitMode
import com.videosplitter.pro.splitter.VideoAspectRatio
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class SavedSplitProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mode: SplitMode,
    val socialPreset: SocialPreset = SocialPreset.WHATSAPP_60,
    val clipDurationSec: Long = 60L,
    val targetParts: Int = 4,
    val maxFileSizeMb: Double = 25.0,
    val videoAspectRatio: VideoAspectRatio = VideoAspectRatio.ORIGINAL,
    val audioOnly: Boolean = false,
    val namingConfig: NamingConfig = NamingConfig()
)

class SplitProfileRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadProfiles(): List<SavedSplitProfile> {
        val raw = prefs.getString(KEY_PROFILES, null)
        if (raw == null) {
            val defaults = defaultProfiles()
            persist(defaults)
            return defaults
        }
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val namingObj = obj.optJSONObject("namingConfig")
                    val naming = if (namingObj != null) {
                        NamingConfig(
                            baseName = namingObj.optString("baseName", "Video"),
                            startNumber = namingObj.optInt("startNumber", 1),
                            digitCount = namingObj.optInt("digitCount", 3),
                            includePartLabel = namingObj.optBoolean("includePartLabel", true),
                            separator = namingObj.optString("separator", "_"),
                            extension = namingObj.optString("extension", "mp4")
                        )
                    } else NamingConfig()

                    val mode = runCatching {
                        SplitMode.valueOf(obj.optString("mode", SplitMode.SOCIAL_PRESETS.name))
                    }.getOrDefault(SplitMode.SOCIAL_PRESETS)

                    val preset = runCatching {
                        SocialPreset.valueOf(obj.optString("socialPreset", SocialPreset.WHATSAPP_60.name))
                    }.getOrDefault(SocialPreset.WHATSAPP_60)

                    val aspectRatio = runCatching {
                        VideoAspectRatio.valueOf(obj.optString("videoAspectRatio", VideoAspectRatio.ORIGINAL.name))
                    }.getOrDefault(VideoAspectRatio.ORIGINAL)

                    add(
                        SavedSplitProfile(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            name = obj.optString("name", "Profile"),
                            mode = mode,
                            socialPreset = preset,
                            clipDurationSec = obj.optLong("clipDurationSec", 60L),
                            targetParts = obj.optInt("targetParts", 4),
                            maxFileSizeMb = obj.optDouble("maxFileSizeMb", 25.0),
                            videoAspectRatio = aspectRatio,
                            audioOnly = obj.optBoolean("audioOnly", false),
                            namingConfig = naming
                        )
                    )
                }
            }
        } catch (_: Exception) {
            defaultProfiles()
        }
    }

    fun saveProfile(profile: SavedSplitProfile): List<SavedSplitProfile> {
        val updated = loadProfiles().filterNot { it.id == profile.id } + profile
        persist(updated)
        return updated
    }

    fun deleteProfile(id: String): List<SavedSplitProfile> {
        val updated = loadProfiles().filterNot { it.id == id }
        persist(updated)
        return updated
    }

    private fun persist(profiles: List<SavedSplitProfile>) {
        val array = JSONArray()
        profiles.forEach { p ->
            val namingObj = JSONObject().apply {
                put("baseName", p.namingConfig.baseName)
                put("startNumber", p.namingConfig.startNumber)
                put("digitCount", p.namingConfig.digitCount)
                put("includePartLabel", p.namingConfig.includePartLabel)
                put("separator", p.namingConfig.separator)
                put("extension", p.namingConfig.extension)
            }
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("mode", p.mode.name)
                put("socialPreset", p.socialPreset.name)
                put("clipDurationSec", p.clipDurationSec)
                put("targetParts", p.targetParts)
                put("maxFileSizeMb", p.maxFileSizeMb)
                put("videoAspectRatio", p.videoAspectRatio.name)
                put("audioOnly", p.audioOnly)
                put("namingConfig", namingObj)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_PROFILES, array.toString()).apply()
    }

    private fun defaultProfiles(): List<SavedSplitProfile> = listOf(
        SavedSplitProfile(
            id = "preset_reels_9_16",
            name = "Reels 9:16 • 60s",
            mode = SplitMode.SOCIAL_PRESETS,
            socialPreset = SocialPreset.SHORTS_REELS_60,
            clipDurationSec = 60L,
            videoAspectRatio = VideoAspectRatio.VERTICAL_9_16_CROP,
            audioOnly = false,
            namingConfig = NamingConfig(baseName = "Reel", digitCount = 2, includePartLabel = true)
        ),
        SavedSplitProfile(
            id = "preset_whatsapp_60",
            name = "WhatsApp 60s",
            mode = SplitMode.SOCIAL_PRESETS,
            socialPreset = SocialPreset.WHATSAPP_60,
            clipDurationSec = 60L,
            videoAspectRatio = VideoAspectRatio.ORIGINAL,
            audioOnly = false,
            namingConfig = NamingConfig(baseName = "Status", digitCount = 2, includePartLabel = true)
        ),
        SavedSplitProfile(
            id = "preset_25mb_share",
            name = "25 MB Cap",
            mode = SplitMode.MAX_FILE_SIZE,
            maxFileSizeMb = 25.0,
            videoAspectRatio = VideoAspectRatio.ORIGINAL,
            audioOnly = false,
            namingConfig = NamingConfig(baseName = "Clip", digitCount = 3, includePartLabel = false)
        ),
        SavedSplitProfile(
            id = "preset_podcast_audio",
            name = "Podcast Audio 5m",
            mode = SplitMode.CUSTOM_DURATION,
            clipDurationSec = 300L,
            videoAspectRatio = VideoAspectRatio.ORIGINAL,
            audioOnly = true,
            namingConfig = NamingConfig(baseName = "Episode", digitCount = 2, includePartLabel = true)
        )
    )

    companion object {
        private const val PREFS_NAME = "video_splitter_profiles_v2"
        private const val KEY_PROFILES = "saved_profiles_json"
    }
}
