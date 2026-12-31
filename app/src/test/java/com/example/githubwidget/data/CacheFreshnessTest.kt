package com.example.githubwidget.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheFreshnessTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L

    @Test fun widgetAndAppCachesRevalidateAfterClockMovesBackward() {
        assertFalse(isCacheFresh(now + 86_400_000L, now, 30 * minute))
        assertFalse(isCacheFresh(now + 1, now, 10 * minute))
    }

    @Test fun profileCacheRevalidatesInsteadOfSuppressingFetchForFutureTimestamp() {
        assertFalse(isCacheFresh(now + 86_400_000L, now, 24 * 60 * minute))
    }

    @Test fun cachedDataRemainsFreshThroughExistingInclusiveThreshold() {
        assertTrue(isCacheFresh(now, now, 30 * minute))
        assertTrue(isCacheFresh(now - 30 * minute, now, 30 * minute))
        assertFalse(isCacheFresh(now - 30 * minute - 1, now, 30 * minute))
    }

    @Test fun legacyUnsetAndInvalidDatesCannotSuppressRefresh() {
        assertFalse(isCacheFresh(0, now, 30 * minute))
        assertFalse(isCacheFresh(Long.MIN_VALUE, now, 30 * minute))
        assertFalse(isCacheFresh(now, now, -1))
    }
}
