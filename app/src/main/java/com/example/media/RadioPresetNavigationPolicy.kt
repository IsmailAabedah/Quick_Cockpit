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
     * A steering-wheel media event is radio-owned only when the event's captured source,
     * the current Logic source and the coordinator's resolved source all still identify Radio.
     * This rejects delayed keys from a source that has already changed.
     */
    fun isCurrentRadioSteeringEvent(
        eventSourceId: Int,
        currentLogicSourceId: Int,
        activeSource: MediaSourceType
    ): Boolean =
        eventSourceId == MediaSourceType.RADIO.logicSourceId &&
            currentLogicSourceId == MediaSourceType.RADIO.logicSourceId &&
            activeSource == MediaSourceType.RADIO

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
