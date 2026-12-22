package com.example.media

import com.example.data.RadioFavoriteEntity
import com.example.model.MediaSourceType

/**
 * Pure routing and preset-order policy. Only RADIO is intercepted; USB and Bluetooth continue
 * through the pre-existing generic transport handlers.
 */
object RadioPresetNavigationPolicy {
    fun usesSavedPresets(source: MediaSourceType): Boolean = source == MediaSourceType.RADIO

    /**
     * The vendor Logic service can temporarily report NONE/UNKNOWN while the radio is still
     * the resolved, playing source. In that case the event's source tag is not necessarily 0:
     * LogicRepository falls back to its current source ID when the callback omits the tag.
     *
     * Accept only radio/unspecified source tags on both sides while the coordinator independently
     * confirms RADIO. A positively identified different source remains stale and is rejected.
     */
    fun isCurrentRadioSteeringEvent(
        eventSourceId: Int,
        currentLogicSourceId: Int,
        activeSource: MediaSourceType
    ): Boolean {
        if (activeSource != MediaSourceType.RADIO) return false

        fun isRadioOrUnresolved(sourceId: Int): Boolean =
            when (MediaSourceType.fromLogicId(sourceId)) {
                MediaSourceType.RADIO,
                MediaSourceType.NONE,
                MediaSourceType.UNKNOWN -> true
                else -> false
            }

        return isRadioOrUnresolved(eventSourceId) &&
            isRadioOrUnresolved(currentLogicSourceId)
    }

    fun nextStation(
        favorites: List<RadioFavoriteEntity>,
        band: Int,
        currentFrequency: Int,
        forward: Boolean
    ): RadioFavoriteEntity? {
        val stations = favorites.asSequence()
            .filter { it.band == band }
            .distinctBy { it.frequencyRaw }
            .sortedBy { it.frequencyRaw }
            .toList()
        if (stations.isEmpty()) return null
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
