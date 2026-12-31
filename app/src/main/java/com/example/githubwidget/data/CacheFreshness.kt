package com.example.githubwidget.data

/**
 * Persisted cache timestamps use wall-clock time, which can move backwards.
 * Future or unset timestamps cannot establish recent successful data.
 */
internal fun isCacheFresh(fetchedAt: Long, now: Long, maxAgeMs: Long): Boolean {
    return fetchedAt > 0 && fetchedAt <= now && maxAgeMs >= 0 && now - fetchedAt <= maxAgeMs
}
