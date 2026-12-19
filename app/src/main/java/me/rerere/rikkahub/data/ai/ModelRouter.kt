package me.rerere.rikkahub.data.ai

import kotlin.uuid.Uuid

/**
 * In-memory smart routing. Successful generation times train a per-model EWMA; candidates are
 * ordered by observed response time (unknown models retain the user's configured order). Failed
 * models enter a temporary cooldown so quota, rate-limit, or availability errors don't get looped.
 * Routing and measurements are process-local and never change the user's saved model choice.
 */
class ModelRouter(
    var nowMs: () -> Long,
) {
    companion object {
        const val DEFAULT_COOLDOWN_MS = 5 * 60 * 1000L
        const val RATE_LIMIT_COOLDOWN_MS = 15 * 60 * 1000L
        private const val LATENCY_OLD_WEIGHT = 0.75
    }

    private val cooldowns = mutableMapOf<Uuid, Long>()
    private val latencyEwmaMs = mutableMapOf<Uuid, Long>()

    fun putCooldown(modelId: Uuid, durationMs: Long = DEFAULT_COOLDOWN_MS) {
        cooldowns[modelId] = nowMs() + durationMs.coerceAtLeast(0L)
    }

    fun isInCooldown(modelId: Uuid): Boolean {
        val expiry = cooldowns[modelId] ?: return false
        if (nowMs() >= expiry) {
            cooldowns.remove(modelId)
            return false
        }
        return true
    }

    /** Record a successful full generation; smooth out one-off long prompts and network jitter. */
    fun recordSuccess(modelId: Uuid, durationMs: Long) {
        val sample = durationMs.coerceAtLeast(1L)
        val previous = latencyEwmaMs[modelId]
        latencyEwmaMs[modelId] = previous?.let {
            (it * LATENCY_OLD_WEIGHT + sample * (1.0 - LATENCY_OLD_WEIGHT)).toLong().coerceAtLeast(1L)
        } ?: sample
        cooldowns.remove(modelId)
    }

    fun estimatedLatencyMs(modelId: Uuid): Long? = latencyEwmaMs[modelId]

    /**
     * Return the fastest eligible favorite. A measured candidate wins over an unmeasured one;
     * ties and unknown measurements preserve [favorites] order. A candidate in cooldown is skipped.
     */
    fun <T> nextRouteCandidate(
        favorites: List<Uuid>,
        findModel: (Uuid) -> T?,
        isUsable: (T) -> Boolean,
        exclude: Set<Uuid>,
    ): T? = favorites.withIndex()
        .asSequence()
        .filter { (_, id) -> id !in exclude && !isInCooldown(id) }
        .mapNotNull { (index, id) -> findModel(id)?.takeIf(isUsable)?.let { Candidate(index, id, it) } }
        .sortedWith { first, second ->
            val latencyOrder = (latencyEwmaMs[first.id] ?: Long.MAX_VALUE)
                .compareTo(latencyEwmaMs[second.id] ?: Long.MAX_VALUE)
            if (latencyOrder != 0) latencyOrder else first.index.compareTo(second.index)
        }
        .firstOrNull()
        ?.model

    private data class Candidate<T>(val index: Int, val id: Uuid, val model: T)
}
