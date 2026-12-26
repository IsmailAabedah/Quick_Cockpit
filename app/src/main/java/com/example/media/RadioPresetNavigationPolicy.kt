package com.example.media

import com.example.data.RadioFavoriteEntity
import com.example.model.MediaSourceType

/**
 * Pure routing and preset-order policy. Only RADIO is intercepted; USB and Bluetooth continue
 * through the pre-existing generic transport handlers.
 */
object RadioPresetNavigationPolicy {
    private const val OPTIMISTIC_SOURCE_TTL_MS = 2_500L

    fun usesSavedPresets(source: MediaSourceType): Boolean = source == MediaSourceType.RADIO

    /**
     * Resolve only the Radio interception decision for steering NEXT/PREVIOUS.
     *
     * LogicRepository updates its source state directly inside the vendor callback, while
     * MediaState is a combine-derived snapshot and can briefly lag that callback. Prefer the
     * live Logic value, honor a still-current explicit source selection, and use MediaState only
     * as a fallback when Logic reports NONE/UNKNOWN. The vendor callback's "extra" is deliberately
     * absent: its source-ID meaning is not verified.
     */
    fun shouldUseRadioPresetsForSteering(
        logicSourceId: Int,
        previousLogicSourceId: Int?,
        resolvedSource: MediaSourceType,
        radioIsActive: Boolean,
        optimisticSource: MediaSourceType?,
        optimisticSourceAtMs: Long?,
        nowMs: Long,
        callActive: Boolean
    ): Boolean {
        if (callActive) return false

        val optimisticAgeMs = optimisticSourceAtMs?.let { nowMs - it }
        val optimisticIsFresh = optimisticSource != null &&
            optimisticAgeMs != null &&
            optimisticAgeMs in 0..OPTIMISTIC_SOURCE_TTL_MS
        val currentLogicSource = MediaSourceType.fromLogicId(logicSourceId)
        val logicChangedAfterLastObservation = previousLogicSourceId != null &&
            previousLogicSourceId != logicSourceId
        val changedToAnotherKnownSource = logicChangedAfterLastObservation &&
            currentLogicSource != MediaSourceType.NONE &&
            currentLogicSource != MediaSourceType.UNKNOWN &&
            currentLogicSource != optimisticSource

        // Preserve an explicit in-flight selection while Logic has not reported a new concrete
        // source (including a temporary NONE state). Once a later callback establishes a different
        // concrete source, discard the old optimistic label and trust that live source.
        if (optimisticIsFresh && !changedToAnotherKnownSource) {
            return optimisticSource == MediaSourceType.RADIO
        }

        return when (currentLogicSource) {
            MediaSourceType.RADIO -> true
            MediaSourceType.NONE, MediaSourceType.UNKNOWN -> resolvedSource == MediaSourceType.RADIO && radioIsActive
            else -> false
        }
    }

    /**
     * Do not let a stale Radio MediaState route an event whose live Logic source is non-radio
     * through nextCurrent()/prevCurrent(), because those legacy functions also dispatch by
     * MediaState. The coordinator waits briefly for the combined state to catch up.
     */
    fun shouldWaitForGenericSourceResolution(
        resolvedSource: MediaSourceType,
        useRadioPresets: Boolean
    ): Boolean = resolvedSource == MediaSourceType.RADIO && !useRadioPresets

    fun isValidStation(favorite: RadioFavoriteEntity): Boolean {
        val range = when (favorite.band) {
            RadioRepository.BAND_FM -> RadioRepository.FM_MIN..RadioRepository.FM_MAX
            RadioRepository.BAND_AM -> RadioRepository.AM_MIN..RadioRepository.AM_MAX
            else -> return false
        }
        return favorite.frequencyRaw in range
    }

    fun nextStation(
        favorites: List<RadioFavoriteEntity>,
        band: Int,
        currentFrequency: Int,
        forward: Boolean
    ): RadioFavoriteEntity? {
        val stations = favorites.asSequence()
            .filter { it.band == band && isValidStation(it) }
            .distinctBy { it.frequencyRaw }
            .sortedBy { it.frequencyRaw }
            .toList()
        if (stations.isEmpty()) return null

        // A single saved station that is already tuned is not a useful target. The repository
        // interprets null as a request for one directional RF seek rather than re-tuning itself.
        if (stations.size == 1 && stations.first().frequencyRaw == currentFrequency) return null

        return if (forward) {
            stations.firstOrNull { it.frequencyRaw > currentFrequency } ?: stations.first()
        } else {
            stations.lastOrNull { it.frequencyRaw < currentFrequency } ?: stations.last()
        }
    }

    fun bankLabel(favorites: List<RadioFavoriteEntity>, favorite: RadioFavoriteEntity): String {
        val sameBand = favorites.asSequence()
            .filter { it.band == favorite.band }
            .distinctBy { it.frequencyRaw }
            .sortedBy { it.frequencyRaw }
            .toList()
        val index = sameBand.indexOfFirst { it.frequencyRaw == favorite.frequencyRaw }.coerceAtLeast(0)
        val maxBank = if (favorite.band == RadioRepository.BAND_AM) 2 else 3
        val bank = (index / 6 + 1).coerceIn(1, maxBank)
        return if (favorite.band == RadioRepository.BAND_AM) "AM$bank" else "FM$bank"
    }
}
