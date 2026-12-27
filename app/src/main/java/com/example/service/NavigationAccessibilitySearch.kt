package com.example.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal enum class NavigationAccessibilitySearchFailure {
    TIMEOUT,
    TEXT_ENTRY_REJECTED,
    SERVICE_INTERRUPTED
}

internal data class NavigationAccessibilitySearchEvent(
    val requestId: Long,
    val packageName: String,
    val failure: NavigationAccessibilitySearchFailure
)

/** Failure-only event channel. Search text is intentionally excluded from the event model. */
internal object NavigationAccessibilitySearchEvents {
    private val mutableEvents = MutableSharedFlow<NavigationAccessibilitySearchEvent>(
        extraBufferCapacity = 8
    )
    val events = mutableEvents.asSharedFlow()

    fun publish(event: NavigationAccessibilitySearchEvent) {
        mutableEvents.tryEmit(event)
    }
}

internal data class NavigationAccessibilityNodeDescriptor(
    val viewId: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val hint: String? = null,
    val editable: Boolean = false,
    val clickable: Boolean = false,
    val visibleToUser: Boolean = true,
    val enabled: Boolean = true
)

/**
 * Conservative selectors for closed-source map search UI.
 *
 * Only a visible, enabled control with an explicit search marker may be used. An ordinary
 * EditText, multiple equally plausible search controls, clear buttons and hidden controls fail
 * closed instead of receiving text or clicks.
 */
internal object NavigationAccessibilitySearchPolicy {
    private val searchMarkers = listOf(
        "search",
        "query",
        "جستجو",
        "جستوجو",
        "یافتن",
        "بحث"
    )
    private val destructiveMarkers = listOf(
        "clear",
        "delete",
        "close",
        "cancel",
        "پاک",
        "حذف",
        "بستن",
        "لغو"
    )

    fun supportsSearchPackage(packageName: String): Boolean = packageName in setOf(
        "org.rajman.neshan.traffic.tehran.navigator",
        "com.baladmaps",
        "ir.balad",
        "ir.balad.offlinemaps"
    )

    fun findSearchInputIndex(nodes: List<NavigationAccessibilityNodeDescriptor>): Int? {
        val candidates = nodes.indices.mapNotNull { index ->
            val node = nodes[index]
            if (!node.visibleToUser || !node.enabled || !node.editable) return@mapNotNull null
            val score = searchScore(node)
            if (score < 2) null else index to score
        }
        return uniqueHighest(candidates)
    }

    fun findSearchTriggerIndex(
        nodes: List<NavigationAccessibilityNodeDescriptor>,
        excludedIndex: Int = -1
    ): Int? {
        val candidates = nodes.indices.mapNotNull { index ->
            if (index == excludedIndex) return@mapNotNull null
            val node = nodes[index]
            if (!node.visibleToUser || !node.enabled || !node.clickable || node.editable) {
                return@mapNotNull null
            }
            val score = searchScore(node)
            if (score < 2) null else index to score
        }
        return uniqueHighest(candidates)
    }

    private fun uniqueHighest(candidates: List<Pair<Int, Int>>): Int? {
        // Any second plausible field/control makes the target ambiguous, even if one label
        // happens to score higher because the provider exposes more metadata for that node.
        return candidates.singleOrNull()?.first
    }

    private fun searchScore(node: NavigationAccessibilityNodeDescriptor): Int {
        val fields = listOf(
            node.viewId to 8,
            node.hint to 6,
            node.contentDescription to 5,
            node.text to 3
        )
        if (fields.any { (value, _) -> containsDestructiveMarker(value) }) return 0
        return fields.sumOf { (value, weight) ->
            if (containsSearchMarker(value)) weight else 0
        }
    }

    private fun containsSearchMarker(value: String?): Boolean {
        val normalized = normalize(value)
        return normalized.isNotEmpty() && searchMarkers.any(normalized::contains)
    }

    private fun containsDestructiveMarker(value: String?): Boolean {
        val normalized = normalize(value)
        return normalized.isNotEmpty() && destructiveMarkers.any(normalized::contains)
    }

    private fun normalize(value: String?): String = value.orEmpty()
        .lowercase()
        .replace("\u200c", "")
        .replace("\u200f", "")
        .replace("\u200e", "")
        .replace("_", "")
        .replace("-", "")
        .replace(" ", "")
}
