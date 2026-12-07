package com.example.media

import com.example.data.CustomStreamEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ParsedStreamEntry(
    val name: String,
    val url: String,
    val groupTitle: String = "",
    val logoUrl: String = ""
)

object M3uPlaylistParser {
    private val attrRegex = Regex("""([A-Za-z0-9_-]+)\s*=\s*"([^"]*)"""")

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun parseText(rawText: String): List<ParsedStreamEntry> {
        val result = ArrayList<ParsedStreamEntry>()
        val seenUrls = HashSet<String>()
        var pendingName: String? = null
        var pendingGroup = ""
        var pendingLogo = ""

        for (rawLine in rawText.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTM3U", ignoreCase = true)) continue
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                var group = ""
                var logo = ""
                var tvgName = ""
                val commaIdx = line.indexOf(',')
                val headerPart = if (commaIdx >= 0) line.substring(0, commaIdx) else line
                for (m in attrRegex.findAll(headerPart)) {
                    val k = m.groupValues[1].lowercase()
                    val v = m.groupValues[2].trim()
                    when (k) {
                        "group-title" -> group = v
                        "tvg-logo" -> logo = v
                        "tvg-name" -> if (tvgName.isEmpty()) tvgName = v
                    }
                }
                val trailingTitle = if (commaIdx >= 0 && commaIdx + 1 < line.length) {
                    line.substring(commaIdx + 1).trim()
                } else {
                    ""
                }
                pendingGroup = group
                pendingLogo = logo
                pendingName = trailingTitle.ifBlank { tvgName }.ifBlank { null }
                continue
            }
            if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                pendingGroup = line.substringAfter(':', "").trim()
                continue
            }
            if (line.startsWith("#")) continue

            if (isSupportedStreamUrl(line) && seenUrls.add(line)) {
                val resolvedName = pendingName ?: deriveChannelNameFromUrl(line)
                result.add(
                    ParsedStreamEntry(
                        name = resolvedName,
                        url = line,
                        groupTitle = pendingGroup,
                        logoUrl = pendingLogo
                    )
                )
            }
            pendingName = null
            pendingGroup = ""
            pendingLogo = ""
        }
        return result
    }

    suspend fun importFromInput(rawOrUrl: String, existingUrls: Set<String>): Result<List<CustomStreamEntity>> {
        val trimmed = rawOrUrl.trim()
        if (trimmed.isEmpty()) return Result.success(emptyList())

        val rawContent = if (
            !trimmed.contains('\n') &&
            (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) &&
            !trimmed.contains("#EXTINF", ignoreCase = true)
        ) {
            withContext(Dispatchers.IO) {
                try {
                    val req = Request.Builder().url(trimmed).build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            return@withContext Result.failure<String>(IllegalStateException("HTTP ${resp.code}"))
                        }
                        val body = resp.body?.string().orEmpty()
                        // If URL returned another non-M3U media stream directly (no #EXTINF & not playlist text)
                        if (body.contains("#EXTINF", ignoreCase = true) || body.contains("#EXTM3U", ignoreCase = true) || body.lines().count { isSupportedStreamUrl(it.trim()) } > 1) {
                            Result.success(body)
                        } else {
                            Result.success(trimmed)
                        }
                    }
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }.getOrElse { return Result.failure(it) }
        } else {
            trimmed
        }

        val parsed = parseText(rawContent)
            .filter { !existingUrls.contains(it.url) }
            .map {
                CustomStreamEntity(
                    name = it.name,
                    url = it.url,
                    groupTitle = it.groupTitle,
                    logoUrl = it.logoUrl,
                    isFavorite = false,
                    lastPlayedMs = 0L
                )
            }
        return Result.success(parsed)
    }

    fun isSupportedStreamUrl(line: String): Boolean {
        val lower = line.lowercase()
        return lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("rtsp://") ||
            lower.startsWith("rtmp://") ||
            lower.startsWith("udp://")
    }

    private fun deriveChannelNameFromUrl(url: String): String {
        val clean = url.substringBefore('?').trimEnd('/')
        val segment = clean.substringAfterLast('/', "").substringBeforeLast('.', "")
        return segment.ifBlank { "Channel" }
    }
}
