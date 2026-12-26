package com.nuvio.app.features.streams

/**
 * Persistence for the last used stream per profile. The payload is one JSON document holding
 * the show-level preferred source and the exact per-episode links, both pruned after 15 days.
 */
expect object LastUsedStreamStorage {
    fun loadPayload(): String?
    fun savePayload(payload: String)
}
