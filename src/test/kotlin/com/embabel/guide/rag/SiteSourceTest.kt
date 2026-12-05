/*
 * Copyright 2024-2026 Embabel Software, Inc.
 * Modifications copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.agent.rag.ingestion.ContentFetcher
import com.embabel.agent.rag.ingestion.FetchResult
import com.embabel.agent.rag.ingestion.RoutingContentFetcher
import com.embabel.agent.rag.ingestion.TikaHierarchicalContentReader
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.util.MimeType
import java.net.URI

class SiteSourceTest {

    /** Serves [pages] by URL, as [contentType], recording each URL fetched. */
    private class FakeFetcher(
        private val pages: Map<String, String>,
        private val contentType: MimeType? = null,
    ) : ContentFetcher {
        val fetched = mutableListOf<String>()
        override fun fetch(uri: URI): FetchResult {
            fetched += uri.toString()
            val body = pages[uri.toString()] ?: error("Not found: $uri")
            return FetchResult(body.toByteArray(), contentType)
        }
    }

    private val drivine = SiteConfig(
        sitemap = "https://drivine.org/sitemap-index.xml",
        include = listOf("https://drivine.org/jvm/**"),
        exclude = listOf("https://drivine.org/jvm/license/"),
    )

    private fun urlset(vararg locs: String) =
        """<?xml version="1.0" encoding="UTF-8"?><urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">""" +
            locs.joinToString("") { "<url><loc>$it</loc></url>" } + "</urlset>"

    @Test
    fun `markdown beside a page is its path without the trailing slash, then md`() {
        assertEquals(
            URI("https://drivine.org/jvm/testing.md"),
            MarkdownSiblingFetcher.markdownOf(URI("https://drivine.org/jvm/testing/")),
        )
        assertEquals(
            URI("https://drivine.org/jvm.md"),
            MarkdownSiblingFetcher.markdownOf(URI("https://drivine.org/jvm/")),
        )
        assertEquals(
            URI("https://drivine.org/jvm/supported-engines/postgres.md"),
            MarkdownSiblingFetcher.markdownOf(URI("https://drivine.org/jvm/supported-engines/postgres")),
        )
    }

    @Test
    fun `a page's markdown source is its path under the source, as VitePress names it`() {
        val source = "https://raw.githubusercontent.com/jdx/mise/v2026.12.3/docs/"
        val raw = "https://raw.githubusercontent.com/jdx/mise/v2026.12.3/docs"
        assertEquals(URI("$raw/getting-started.md"), MarkdownSiblingFetcher.sourceOf(URI("https://mise.jdx.dev/getting-started.html"), source))
        assertEquals(URI("$raw/cli/diff.md"), MarkdownSiblingFetcher.sourceOf(URI("https://mise.jdx.dev/cli/diff"), source))
        assertEquals(URI("$raw/dev-tools/index.md"), MarkdownSiblingFetcher.sourceOf(URI("https://mise.jdx.dev/dev-tools/"), source))
        assertEquals(URI("$raw/index.md"), MarkdownSiblingFetcher.sourceOf(URI("https://mise.jdx.dev/"), source))
    }

    @Test
    fun `a site with a markdown source is fetched from there, and other sites from beside their pages`() {
        val mise = SiteConfig(
            sitemap = "https://mise.jdx.dev/sitemap.xml",
            include = listOf("https://mise.jdx.dev/**"),
            markdownSource = "https://raw.githubusercontent.com/jdx/mise/v2026.12.3/docs",
        )
        val fake = FakeFetcher(
            mapOf(
                "https://raw.githubusercontent.com/jdx/mise/v2026.12.3/docs/tasks/index.md" to "# Tasks",
                "https://drivine.org/jvm/testing.md" to "# Testing",
            )
        )
        val fetcher = MarkdownSiblingFetcher(fake, listOf(mise, drivine))

        assertEquals("# Tasks", fetcher.fetch(URI("https://mise.jdx.dev/tasks/")).content.decodeToString())
        assertEquals("# Testing", fetcher.fetch(URI("https://drivine.org/jvm/testing/")).content.decodeToString())
    }

    @Test
    fun `markdown beside a page drops its query and fragment`() {
        assertEquals(
            URI("https://drivine.org/jvm/testing.md"),
            MarkdownSiblingFetcher.markdownOf(URI("https://drivine.org/jvm/testing/?x=1#setup")),
        )
    }

    @Test
    fun `markdown beside a site's root page is index md`() {
        assertEquals(URI("https://hub.embabel.com/index.md"), MarkdownSiblingFetcher.markdownOf(URI("https://hub.embabel.com/")))
        assertEquals(URI("https://hub.embabel.com/index.md"), MarkdownSiblingFetcher.markdownOf(URI("https://hub.embabel.com")))
    }

    @Test
    fun `sibling fetcher refuses HTML, as a site serving its app for every path answers a missing page`() {
        val fake = FakeFetcher(
            mapOf("https://hub.embabel.com/reference/nope.md" to "<!DOCTYPE html><html></html>"),
            MimeType("text", "html", Charsets.UTF_8),
        )
        val failure = assertThrows<IllegalStateException> {
            MarkdownSiblingFetcher(fake).fetch(URI("https://hub.embabel.com/reference/nope"))
        }
        assertTrue(failure.message!!.contains("https://hub.embabel.com/reference/nope.md"), failure.message)
    }

    @Test
    fun `sibling fetcher fetches the markdown and calls it markdown`() {
        val fake = FakeFetcher(mapOf("https://drivine.org/jvm/testing.md" to "# Testing"))
        val result = MarkdownSiblingFetcher(fake).fetch(URI("https://drivine.org/jvm/testing/"))

        assertEquals(listOf("https://drivine.org/jvm/testing.md"), fake.fetched)
        assertEquals("# Testing", result.content.decodeToString())
        assertEquals("text/markdown", "${result.contentType?.type}/${result.contentType?.subtype}")
    }

    @Test
    fun `a site ingests pages it includes and doesn't exclude`() {
        assertTrue(drivine.ingests("https://drivine.org/jvm/"))
        assertTrue(drivine.ingests("https://drivine.org/jvm/supported-engines/postgres/"))
        assertFalse(drivine.ingests("https://drivine.org/jvm/license/"))
        assertFalse(drivine.ingests("https://drivine.org/ts/quick-start/"))
        assertFalse(drivine.ingests("https://drivine.org/"))
    }

    @Test
    fun `site pages follow a sitemap index and keep the sitemap's order`() {
        val fake = FakeFetcher(
            mapOf(
                "https://drivine.org/sitemap-index.xml" to
                    """<?xml version="1.0"?><sitemapindex xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">""" +
                    "<sitemap><loc>https://drivine.org/sitemap-0.xml</loc></sitemap></sitemapindex>",
                "https://drivine.org/sitemap-0.xml" to urlset(
                    "https://drivine.org/",
                    "https://drivine.org/jvm/",
                    "https://drivine.org/jvm/license/",
                    "https://drivine.org/jvm/testing/",
                    "https://drivine.org/ts/quick-start/",
                    "https://drivine.org/jvm/testing/",
                ),
            )
        )

        assertEquals(
            listOf("https://drivine.org/jvm/", "https://drivine.org/jvm/testing/"),
            SitePages(fake).pages(drivine),
        )
    }

    @Test
    fun `site pages unescape the sitemap's XML entities`() {
        val site = SiteConfig(sitemap = "https://example.com/sitemap.xml", include = listOf("https://example.com/**"))
        val fake = FakeFetcher(
            mapOf("https://example.com/sitemap.xml" to urlset("https://example.com/a-&amp;-b/"))
        )

        assertEquals(listOf("https://example.com/a-&-b/"), SitePages(fake).pages(site))
    }

    @Test
    fun `a page read through its site's route keeps the page's URL and its headings`() {
        val fake = FakeFetcher(
            mapOf(
                "https://drivine.org/jvm/testing.md" to
                    "# Testing\n\nIntro.\n\n## Automated Test Configuration\n\nUse Testcontainers.\n"
            )
        )
        val routed = RoutingContentFetcher(
            FakeFetcher(emptyMap()),
            listOf("https://drivine.org/jvm/**" to MarkdownSiblingFetcher(fake)),
        )

        val document = TikaHierarchicalContentReader(routed).parseUrl("https://drivine.org/jvm/testing/")

        assertEquals("https://drivine.org/jvm/testing/", document.uri)
        val titles = document.descendants().map { it.title }.toList()
        assertTrue(titles.contains("Automated Test Configuration"), "sections: $titles")
    }

    private val hub = SiteConfig(
        sitemap = "https://hub.embabel.com/sitemap.xml",
        include = listOf("https://hub.embabel.com/**"),
    )

    private fun hubFetcher(publishedVersion: String) = FakeFetcher(
        mapOf(
            "https://hub.embabel.com/sitemap.xml" to
                urlset("https://hub.embabel.com/", "https://hub.embabel.com/reference/flow"),
            "https://hub.embabel.com/docs-version.txt" to "$publishedVersion\n",
        )
    )

    @Test
    fun `a versioned site's pages are ingested when it says they're at its version`() {
        val docs = hub.copy(version = "1.5.4", versionUrl = "https://hub.embabel.com/docs-version.txt")

        assertEquals(
            listOf("https://hub.embabel.com/", "https://hub.embabel.com/reference/flow"),
            SitePages(hubFetcher("1.5.4")).pages(docs),
        )
    }

    @Test
    fun `a versioned site's pages are refused when it says they're at another version`() {
        val docs = hub.copy(version = "1.5.5", versionUrl = "https://hub.embabel.com/docs-version.txt")
        val fake = hubFetcher("1.5.4")

        val failure = assertThrows<IllegalStateException> { SitePages(fake).pages(docs) }

        assertTrue(failure.message!!.contains("are at 1.5.4, not at 1.5.5"), failure.message)
        assertEquals(listOf("https://hub.embabel.com/docs-version.txt"), fake.fetched, "the sitemap isn't read")
    }

    @Test
    fun `a site without a version URL isn't checked`() {
        assertEquals(2, SitePages(hubFetcher("anything")).pages(hub.copy(version = "1.5.4")).size)
    }
}
