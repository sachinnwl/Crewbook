package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdaterParserTest {

    @Test
    fun parseTagVersion_supportsStandardDeduplicatedAndBuildFormats() {
        assertEquals("3.7" to 25, AppUpdater.parseTagVersion("v3.7-b25"))
        assertEquals("4.0" to 26, AppUpdater.parseTagVersion("v4.0-b26-a1b2c3d"))
        assertEquals("4.0.1" to 27, AppUpdater.parseTagVersion("4.0.1_build27"))
        assertNull(AppUpdater.parseTagVersion("latest"))
        assertNull(AppUpdater.parseTagVersion("v4.0-b0"))
        assertNull(AppUpdater.parseTagVersion(""))
    }

    @Test
    fun parseMarkdownChangelogSections_extractsCategorizedSectionsAndSkipsMetadata() {
        val md = """
            ## CrewBook v4.0 (Build 26)

            | Field | Value |
            | --- | --- |
            | Build | 26 |

            ### New Features
            - **Executive theme** with `Slate & Emerald` palette
            - Quick Jump palette ([docs](https://example.com))

            ### Bug Fixes
            * Fixed private asset retry on 403

            ### Improvements & Maintenance
            - Tightened ledger row density

            **Full Changelog:** https://github.com/sachinnwl/Crewbook/compare/v3.7-b25...v4.0-b26
            - Should not appear
        """.trimIndent()

        val sections = AppUpdater.parseMarkdownChangelogSections(md)
        assertEquals(3, sections.size)
        assertEquals("New Features", sections[0].title)
        assertEquals(
            listOf("Executive theme with Slate & Emerald palette", "Quick Jump palette (docs)"),
            sections[0].items
        )
        assertEquals("Bug Fixes", sections[1].title)
        assertEquals(listOf("Fixed private asset retry on 403"), sections[1].items)
        assertEquals("Improvements & Maintenance", sections[2].title)
        assertEquals(listOf("Tightened ledger row density"), sections[2].items)
    }

    @Test
    fun parseReleaseJson_prefersCrewBookApkAndUsesVersionJsonAsset() {
        val releaseJson = """
            {
              "tag_name": "v4.0-b26",
              "published_at": "2026-12-28T09:15:00Z",
              "body": "### New Features\n- Executive overhaul\n### Bug Fixes\n- Updater fix",
              "assets": [
                {
                  "name": "other-debug.apk",
                  "browser_download_url": "https://github.com/sachinnwl/Crewbook/releases/download/v4.0-b26/other-debug.apk",
                  "url": "https://api.github.com/repos/sachinnwl/Crewbook/releases/assets/1"
                },
                {
                  "name": "CrewBook.apk",
                  "browser_download_url": "https://github.com/sachinnwl/Crewbook/releases/download/v4.0-b26/CrewBook.apk",
                  "url": "https://api.github.com/repos/sachinnwl/Crewbook/releases/assets/2"
                }
              ]
            }
        """.trimIndent()

        val versionAsset = """
            {
              "versionCode": 26,
              "versionName": "4.0",
              "apkUrl": "CrewBook.apk",
              "releaseNotes": "Major v4.0 release",
              "changes": ["Crisp Slate & Emerald theme"],
              "publishedAt": "2026-12-28"
            }
        """.trimIndent()

        val publicConfig = UpdateConfig(repoInput = "sachinnwl/Crewbook", githubToken = "")
        val publicResult = AppUpdater.parseReleaseJson(releaseJson, publicConfig, versionAsset)
        assertTrue(publicResult.isSuccess)
        val publicMeta = publicResult.getOrThrow()
        assertEquals(26, publicMeta.versionCode)
        assertEquals("4.0", publicMeta.versionName)
        assertEquals("GitHub Release", publicMeta.sourceLabel)
        assertEquals("v4.0-b26", publicMeta.releaseTag)
        assertEquals(
            "https://github.com/sachinnwl/Crewbook/releases/download/v4.0-b26/CrewBook.apk",
            publicMeta.apkUrl
        )
        assertEquals(
            "https://api.github.com/repos/sachinnwl/Crewbook/releases/assets/2",
            publicMeta.assetApiUrl
        )
        assertEquals(2, publicMeta.changelogSections.size)

        val privateConfig = UpdateConfig(repoInput = "sachinnwl/Crewbook", githubToken = "ghp_test")
        val privateMeta = AppUpdater.parseReleaseJson(releaseJson, privateConfig, versionAsset).getOrThrow()
        assertEquals(
            "https://api.github.com/repos/sachinnwl/Crewbook/releases/assets/2",
            privateMeta.apkUrl
        )
    }

    @Test
    fun parseReleaseJson_fallsBackToTagWhenVersionJsonMissingAndRejectsNoApk() {
        val releaseWithoutManifest = """
            {
              "tag_name": "v4.1-b27-deadbee",
              "published_at": "2026-12-29T10:00:00Z",
              "body": "### Bug Fixes\n- Hotfix",
              "assets": [
                {
                  "name": "CrewBook.apk",
                  "browser_download_url": "https://github.com/sachinnwl/Crewbook/releases/download/v4.1-b27-deadbee/CrewBook.apk",
                  "url": "https://api.github.com/repos/sachinnwl/Crewbook/releases/assets/9"
                }
              ]
            }
        """.trimIndent()

        val config = UpdateConfig(repoInput = "sachinnwl/Crewbook")
        val parsed = AppUpdater.parseReleaseJson(releaseWithoutManifest, config, null).getOrThrow()
        assertEquals(27, parsed.versionCode)
        assertEquals("4.1", parsed.versionName)
        assertEquals("2026-12-29", parsed.publishedAt)
        assertEquals(listOf("Hotfix"), parsed.changes)

        val noApkJson = """{ "tag_name": "v4.1-b27", "assets": [] }"""
        assertTrue(AppUpdater.parseReleaseJson(noApkJson, config, null).isFailure)
    }

    @Test
    fun resolveApkUrl_handlesRelativeBlobHttpsAndBlocksHttp() {
        val config = UpdateConfig(repoInput = "sachinnwl/Crewbook", branch = "main")
        assertEquals(
            "https://raw.githubusercontent.com/sachinnwl/Crewbook/main/CrewBook.apk",
            AppUpdater.resolveApkUrl(config, "CrewBook.apk")
        )
        assertEquals(
            "https://raw.githubusercontent.com/sachinnwl/Crewbook/main/CrewBook.apk",
            AppUpdater.resolveApkUrl(config, "https://github.com/sachinnwl/Crewbook/blob/main/CrewBook.apk")
        )
        assertNotNull(AppUpdater.latestReleaseApiUrl(config))
        assertNull(AppUpdater.resolveApkUrl(config, "http://example.com/CrewBook.apk"))
    }
}
