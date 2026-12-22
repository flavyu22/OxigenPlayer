// SPDX-License-Identifier: GPL-3.0-only
package com.oxigenplayer.app

/**
 * Orders the engines tried by the AUTO translation mode.
 *
 * Engines that keep subtitle text on the device or on the local network always come before cloud
 * ones, so one slow local answer cannot turn a cloud service into the first choice for the rest
 * of the film. A local engine that fails [MAX_LOCAL_ERRORS] times in a row is skipped for
 * [LOCAL_RETRY_INTERVAL_MS], which keeps an unreachable server from delaying every line.
 */
internal class AutomaticProviderPolicy(
    private val nowMs: () -> Long,
) {
    private val localErrors = mutableMapOf<TranslationSource, Int>()
    private val localSkippedSinceMs = mutableMapOf<TranslationSource, Long>()
    private var preferredCloud: TranslationSource? = null

    @Synchronized
    fun order(
        available: List<TranslationSource>,
        isLocal: (TranslationSource) -> Boolean,
    ): List<TranslationSource> {
        val now = nowMs()
        localSkippedSinceMs.entries
            .filter { now - it.value >= LOCAL_RETRY_INTERVAL_MS }
            .map { it.key }
            .forEach { provider ->
                localSkippedSinceMs.remove(provider)
                localErrors.remove(provider)
            }
        val (local, cloud) = available.partition(isLocal)
        return local.filterNot(localSkippedSinceMs::containsKey) +
            cloud.sortedByDescending { it == preferredCloud }
    }

    @Synchronized
    fun onSuccess(provider: TranslationSource, isLocal: Boolean) {
        if (isLocal) {
            localErrors.remove(provider)
            localSkippedSinceMs.remove(provider)
        } else {
            preferredCloud = provider
        }
    }

    @Synchronized
    fun onFailure(provider: TranslationSource, isLocal: Boolean) {
        if (isLocal) {
            val errors = (localErrors[provider] ?: 0) + 1
            localErrors[provider] = errors
            if (errors == MAX_LOCAL_ERRORS) localSkippedSinceMs[provider] = nowMs()
        } else if (preferredCloud == provider) {
            preferredCloud = null
        }
    }

    @Synchronized
    fun reset() {
        localErrors.clear()
        localSkippedSinceMs.clear()
        preferredCloud = null
    }

    companion object {
        const val MAX_LOCAL_ERRORS = 3
        const val LOCAL_RETRY_INTERVAL_MS = 300_000L
    }
}
