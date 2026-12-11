package com.example.githubwidget.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GitHubApiContributionsTest {
    private val today = LocalDate.of(2026, 12, 3)

    @Test fun webLinksAcceptHttpAndHttpsAndRejectInvalidSchemes() {
        assertEquals("https://example.com/about", GitHubApi.webUrl("example.com/about"))
        assertEquals("http://example.com/about", GitHubApi.webUrl("http://example.com/about"))
        for (url in listOf("ftp://example.com", "javascript:alert(1)", "https:///missing-host",
            "https://user@example.com", "https://example.com/a b")) {
            assertNull(url, GitHubApi.webUrl(url))
        }
    }

    @Test fun avatarDownloadsRejectInvalidUrlsBeforeNetworking() {
        for (url in listOf("http://example.com/avatar.png", "example.com/avatar.png",
            "//example.com/avatar.png", "file:///tmp/avatar.png", "https:///avatar.png",
            "https://github.com@example.com/avatar.png", "https://example.com:65536/avatar.png")) {
            assertNull(url, GitHubApi.fetchAvatar(url))
        }
        assertEquals("avatars.githubusercontent.com",
            GitHubApi.httpsUri("HTTPS://avatars.githubusercontent.com/u/1")?.host)
    }

    @Test fun skipsNonObjectRowsAndPreservesValidDays() {
        val result = GitHubApi.parseContributions("octocat", """
            {"total":{"lastYear":7},"contributions":[
                null, 42, "unexpected", [],
                {"date":"2026-12-03","count":4,"level":9},
                {"date":"2026-12-03","count":40,"level":2},
                {"date":"2026-12-02","count":3,"level":-1},
                {"date":"2026-12-04","count":8},
                {"date":"invalid","count":1},
                {"count":1},
                {"date":"2026-12-01","count":-1}
            ]}
        """.trimIndent(), today)

        assertEquals("octocat", result.username)
        assertEquals(7, result.totalLastYear)
        assertEquals(listOf(Day(today.minusDays(1), 3, 0), Day(today, 4, 4)), result.days)
    }

    @Test fun whollyUnusableCalendarsFailWithoutReplacingCachedData() {
        val bodies = listOf(
            "{",
            """{"contributions":[]}""",
            """{"contributions":[{"date":"invalid","count":1}]}""",
        )

        for (body in bodies) {
            assertThrows(FetchError.Server::class.java) {
                GitHubApi.parseContributions("octocat", body, today)
            }
        }
    }

    @Test fun missingCalendarStillFailsInsteadOfReturningAnEmptySuccess() {
        assertThrows(FetchError.Server::class.java) {
            GitHubApi.parseContributions("octocat", """{"total":{"lastYear":7}}""", today)
        }
    }
}
