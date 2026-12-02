package com.example.githubwidget.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    @Test
    fun buildMetadataDoesNotChangeVersionPrecedence() {
        assertFalse(AppUpdate.isNewer("v3.8.0+42", "3.8.0"))
        assertFalse(AppUpdate.isNewer("3.8.0+build.42", "3.8.0+build.7"))
        assertTrue(AppUpdate.isNewer("v3.9.0", "3.8.0+42"))
    }
}
