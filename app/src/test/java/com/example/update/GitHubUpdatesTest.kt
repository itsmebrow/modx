package com.example.update

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GitHubUpdatesTest {
    private val asset = JSONObject().put("state", "uploaded").put("name", "CineFlix-16.apk")
        .put("size", 1234L).put("browser_download_url", "https://github.com/itsmebrow/modx/releases/download/v4.11/CineFlix-16.apk")
    private val release = JSONObject().put("tag_name", "v4.11").put("body", "Notes")
        .put("prerelease", false).put("draft", false).put("assets", org.json.JSONArray().put(asset))

    @Test fun acceptsNewStableApkOnly() {
        val result = requireNotNull(GitHubUpdates.parse(release, 15))
        assertEquals(16, result.code)
        assertEquals("4.11", result.version)
        assertEquals(1234L, result.bytes)
        assertNull(GitHubUpdates.parse(release, 16))
        assertNull(GitHubUpdates.parse(release, 17))
    }

    @Test fun ignoresPreviewAndDraft() {
        assertNull(GitHubUpdates.parse(release.put("prerelease", true), 15))
        assertNull(GitHubUpdates.parse(release.put("prerelease", false).put("draft", true), 15))
    }

    @Test fun ignoresMissingOrIncompleteAssets() {
        assertNull(GitHubUpdates.parse(JSONObject(), 15))
        asset.put("state", "new")
        assertNull(GitHubUpdates.parse(release, 15))
        asset.put("state", "uploaded").put("size", 0)
        assertNull(GitHubUpdates.parse(release, 15))
    }

    @Test fun rejectsForeignOrMismatchedAsset() {
        asset.put("browser_download_url", "https://example.org/CineFlix-16.apk")
        assertNull(GitHubUpdates.parse(release, 15))
        asset.put("browser_download_url", "https://github.com/itsmebrow/modx/releases/download/v4.10/CineFlix-16.apk")
        assertNull(GitHubUpdates.parse(release, 15))
    }
}
