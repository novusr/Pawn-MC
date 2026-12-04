package com.rvdjv.pawnmc.apps_data.data_update

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {
    @Test
    fun parseGitHubRelease_keepsLegacyAndNewerArchivesApart() {
        // A release that only publishes the legacy package must not be offered to the
        // newer build: the two APKs have different application ids and installing the
        // wrong one fails. This is the "legacy always updates, newer never does" bug.
        val json = JSONObject(
            """
            {
              "tag_name": "v1.5.100",
              "assets": [
                {
                  "name": "app-android-7-8-nougat.zip",
                  "browser_download_url": "https://example.com/app-android-7-8-nougat.zip"
                }
              ]
            }
            """.trimIndent()
        )

        val release = parseGitHubRelease(json)

        assertEquals("https://example.com/app-android-7-8-nougat.zip", release.archiveUrl(isNougatBuild = true))
        assertEquals(null, release.archiveUrl(isNougatBuild = false))
    }

    @Test
    fun parseGitHubRelease_readsCiReleaseArchives() {
        // CI uploads `app-android-<label>-release` artifacts; a zip of those assets must
        // still resolve per flavor instead of being treated as legacy-only.
        val json = JSONObject(
            """
            {
              "tag_name": "v1.5.100",
              "assets": [
                {
                  "name": "app-android-7-8-nougat.zip",
                  "browser_download_url": "https://example.com/app-android-7-8-nougat.zip"
                },
                {
                  "name": "app-android-8-15-newer.zip",
                  "browser_download_url": "https://example.com/app-android-8-15-newer.zip"
                }
              ]
            }
            """.trimIndent()
        )

        val release = parseGitHubRelease(json)

        assertEquals("https://example.com/app-android-7-8-nougat.zip", release.archiveUrl(isNougatBuild = true))
        assertEquals("https://example.com/app-android-8-15-newer.zip", release.archiveUrl(isNougatBuild = false))
    }

    @Test
    fun compareVersions_handlesGitHubVersionFormats() {
        assertTrue(UpdateManager.compareVersions("1.5.1", "1.4.2") > 0)
        assertTrue(UpdateManager.compareVersions("v1.4.0", "1.4.0") == 0)
        assertTrue(UpdateManager.compareVersions("1.4.1", "1.4.0") > 0)
        assertTrue(UpdateManager.compareVersions("1.4.0-beta", "1.4.0") < 0)
    }

    @Test
    fun parseGitHubRelease_selectsSeparateAndroidFlavorArchives() {
        val json = JSONObject(
            """
            {
              "tag_name": "v1.5.100",
              "assets": [
                {
                  "name": "app-android-7-8-debug.zip",
                  "browser_download_url": "https://example.com/app-android-7-8-debug.zip"
                },
                {
                  "name": "app-android-8-15-debug.zip",
                  "browser_download_url": "https://example.com/app-android-8-15-debug.zip"
                }
              ]
            }
            """.trimIndent()
        )

        val release = parseGitHubRelease(json)

        assertEquals("https://example.com/app-android-7-8-debug.zip", release.nougatArchiveUrl)
        assertEquals("https://example.com/app-android-8-15-debug.zip", release.newerArchiveUrl)
        assertEquals("https://example.com/app-android-7-8-debug.zip", release.archiveUrl(isNougatBuild = true))
        assertEquals("https://example.com/app-android-8-15-debug.zip", release.archiveUrl(isNougatBuild = false))
        assertEquals(null, release.copy(nougatArchiveUrl = null).archiveUrl(isNougatBuild = true))
        assertEquals(null, release.copy(newerArchiveUrl = null).archiveUrl(isNougatBuild = false))
    }

    @Test
    fun parseGitHubRelease_doesNotUseNougatArchiveForNewerBuilds() {
        val json = JSONObject(
            """
            {
              "tag_name": "v1.5.100",
              "assets": [
                {
                  "name": "app-android-7-8-debug.zip",
                  "browser_download_url": "https://example.com/app-android-7-8-debug.zip"
                }
              ]
            }
            """.trimIndent()
        )

        val release = parseGitHubRelease(json)

        assertEquals("https://example.com/app-android-7-8-debug.zip", release.archiveUrl(isNougatBuild = true))
        assertEquals(null, release.archiveUrl(isNougatBuild = false))
    }

    @Test
    fun parseGitHubRelease_fallsBackToApkForOlderReleases() {
        val json = JSONObject(
            """
            {
              "tag_name": "v1.5.100",
              "assets": [
                {
                  "name": "pawnmc-1.5.100-debug.apk",
                  "browser_download_url": "https://example.com/pawnmc-1.5.100-debug.apk"
                }
              ]
            }
            """.trimIndent()
        )

        val release = parseGitHubRelease(json)

        assertEquals("https://example.com/pawnmc-1.5.100-debug.apk", release.archiveUrl(isNougatBuild = true))
        assertEquals("https://example.com/pawnmc-1.5.100-debug.apk", release.archiveUrl(isNougatBuild = false))
    }

    @Test
    fun parseGitHubRelease_readsReleaseNotesAndApkAsset() {
        val json = JSONObject(
            """
            {
              "tag_name": "v1.5.100",
              "html_url": "https://github.com/novusr/Pawn-MC/releases/tag/v1.5.100",
              "body": "# Changelog\n\n- Ispravlena oshibka\n\n**important**",
              "assets": [
                {
                  "name": "pawnmc-1.5.100-debug.apk",
                  "browser_download_url": "https://example.com/pawnmc-1.5.100-debug.apk"
                }
              ]
            }
            """.trimIndent()
        )

        val release = parseGitHubRelease(json)

        assertEquals("v1.5.100", release.version)
        assertEquals("https://example.com/pawnmc-1.5.100-debug.apk", release.nougatArchiveUrl)
        assertEquals("https://example.com/pawnmc-1.5.100-debug.apk", release.newerArchiveUrl)
        assertEquals("https://example.com/pawnmc-1.5.100-debug.apk", release.archiveUrl(isNougatBuild = true))
        assertEquals("https://example.com/pawnmc-1.5.100-debug.apk", release.archiveUrl(isNougatBuild = false))
        assertTrue(release.bodyMarkdown.contains("Ispravlena oshibka"))
        assertTrue(release.bodyMarkdown.contains("important"))
    }
}
