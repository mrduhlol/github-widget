package com.example.githubwidget.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    @Test
    fun stableReleaseSupersedesPrereleasesOfTheSameVersion() {
        assertTrue(AppUpdate.isNewer("3.8", "3.8-beta1"))
        assertFalse(AppUpdate.isNewer("3.8-beta1", "3.8"))
        assertFalse(AppUpdate.isNewer("3.8-1", "3.8"))
        assertTrue(AppUpdate.isNewer("3.8.0", "3.8-1"))
    }

    @Test
    fun comparesVersionCoreBeforePrereleaseIdentifiers() {
        assertTrue(AppUpdate.isNewer("3.9-beta1", "3.8"))
        assertFalse(AppUpdate.isNewer("3.8", "3.9-beta1"))
        assertTrue(AppUpdate.isNewer("3.2147483648", "3.2147483647"))
    }

    @Test
    fun comparesPrereleaseIdentifiersByTypeAndPosition() {
        assertTrue(AppUpdate.isNewer("3.8-rc1", "3.8-beta1"))
        assertFalse(AppUpdate.isNewer("3.8-beta1", "3.8-rc1"))
        assertTrue(AppUpdate.isNewer("3.8-beta", "3.8-10"))
        assertTrue(AppUpdate.isNewer("3.8-beta.10", "3.8-beta.2"))
        assertTrue(AppUpdate.isNewer("3.8-beta.1", "3.8-beta"))
        assertFalse(AppUpdate.isNewer("3.8-beta.1+new", "3.8.0-beta.1+old"))
    }

    @Test
    fun malformedTagsDoNotTriggerUpdates() {
        assertFalse(AppUpdate.isNewer("4.0-", "3.8"))
        assertFalse(AppUpdate.isNewer("4.0-beta..1", "3.8"))
        assertFalse(AppUpdate.isNewer("4.0", "unknown"))
    }

    @Test
    fun buildMetadataDoesNotChangeVersionPrecedence() {
        assertFalse(AppUpdate.isNewer("v3.8.0+42", "3.8.0"))
        assertFalse(AppUpdate.isNewer("3.8.0+build.42", "3.8.0+build.7"))
        assertTrue(AppUpdate.isNewer("v3.9.0", "3.8.0+42"))
    }
}
