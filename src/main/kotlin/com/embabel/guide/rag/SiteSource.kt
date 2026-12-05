/*
 * Copyright 2024-2026 Embabel Software, Inc.
 * Modifications copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.agent.rag.ingestion.ContentFetcher
import com.embabel.agent.rag.ingestion.FetchResult
import org.springframework.util.AntPathMatcher
import org.springframework.util.MimeType
import java.net.URI
import java.nio.charset.StandardCharsets

/**
 * A site whose pages are ingested one document to a page, each under the page's own URL, from the
 * markdown the site serves beside it (`/jvm/testing/` as `/jvm/testing.md`; see [MarkdownSiblingFetcher]).
 * A pack lists its sites under `sites`. Adapted from embabel/guide.
 *
 * @param sitemap    the site's sitemap: a `urlset` of pages, or a `sitemapindex` of further sitemaps
 * @param include    Ant patterns of page URLs to ingest, such as `https://drivine.org/jvm/` then `**` for
 *                   every page under `/jvm/`
 * @param exclude    Ant patterns of page URLs to leave out, though included
 * @param version    the version the pages must be at, checked against [versionUrl]; blank for no check
 * @param versionUrl where the site says which version its pages are. When it names another than
 *                   [version], none of the pages is ingested: they would be the wrong version.
 * @param markdownSource where the site's markdown sources are, when the site doesn't serve them beside its
 *                   pages: a base URL such as a repository's docs folder at a release tag
 *                   (`https://raw.githubusercontent.com/jdx/mise/v2026.12.3/docs/`). See
 *                   [MarkdownSiblingFetcher.sourceOf].
 */
data class SiteConfig(
    val sitemap: String,
    val include: List<String>,
    val exclude: List<String> = emptyList(),
    val version: String = "",
    val versionUrl: String? = null,
    val markdownSource: String? = null,
) {
    private val matcher get() = AntPathMatcher()

    /** Whether this site ingests the page at [url]. */
    fun ingests(url: String): Boolean =
        include.any { matcher.match(it, url) } && exclude.none { matcher.match(it, url) }
}

/**
 * The pages of a [SiteConfig], read from its sitemap: each `<loc>` the site [SiteConfig.ingests], in the
 * sitemap's order. A sitemap index is followed to the sitemaps it lists.
 */
class SitePages(private val fetcher: ContentFetcher) {

    /**
     * The pages of [site] in its sitemap's order. When the site has a [SiteConfig.versionUrl] and a
     * [SiteConfig.version], this throws unless the site says it is at that version (for example, a site
     * not yet rebuilt after a release), so no page of another version goes into the store.
     */
    fun pages(site: SiteConfig): List<String> {
        if (site.version.isNotBlank() && site.versionUrl != null) {
            val published = fetcher.fetch(URI(site.versionUrl)).content.toString(StandardCharsets.UTF_8).trim()
            check(published == site.version) {
                "${site.versionUrl} says the pages of ${site.sitemap} are at $published, not at ${site.version}: " +
                    "they aren't ingested until it does"
            }
        }
        return locs(site.sitemap).filter(site::ingests).distinct()
    }

    private fun locs(sitemap: String, depth: Int = 0): List<String> {
        val xml = fetcher.fetch(URI(sitemap)).content.toString(StandardCharsets.UTF_8)
        val locs = LOC.findAll(xml).map { unescape(it.groupValues[1].trim()) }.toList()
        if (!xml.contains("<sitemapindex")) return locs
        require(depth < MAX_INDEX_DEPTH) { "Sitemap index nested more than $MAX_INDEX_DEPTH deep at $sitemap" }
        return locs.flatMap { locs(it, depth + 1) }
    }

    private fun unescape(text: String) = text
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'")
        .replace("&amp;", "&")

    private companion object {
        val LOC = Regex("<loc>([^<]+)</loc>")
        const val MAX_INDEX_DEPTH = 3
    }
}

/**
 * Fetches a page's markdown from beside it, where the site serves it: `https://drivine.org/jvm/testing/`
 * from `https://drivine.org/jvm/testing.md`, and a site's root page from `/index.md`. A page of a site
 * with a [SiteConfig.markdownSource] comes from there instead ([sourceOf]). The document keeps the page's
 * URL, so links go to the page.
 */
class MarkdownSiblingFetcher(
    private val delegate: ContentFetcher,
    private val sites: List<SiteConfig> = emptyList(),
) : ContentFetcher {

    override fun fetch(uri: URI): FetchResult {
        val source = sites.firstOrNull { it.markdownSource != null && it.ingests(uri.toString()) }?.markdownSource
        val markdown = if (source != null) sourceOf(uri, source) else markdownOf(uri)
        val result = delegate.fetch(markdown)
        // A site that serves its app for every path (Embabel Hub) answers a missing page with HTML.
        check(result.contentType?.isCompatibleWith(HTML) != true) { "$markdown is HTML, not markdown: no such page" }
        return FetchResult(result.content, MARKDOWN)
    }

    companion object {
        private val MARKDOWN = MimeType("text", "markdown", StandardCharsets.UTF_8)
        private val HTML = MimeType("text", "html")

        /**
         * The markdown beside the page at [page]: its path without the trailing slash, then `.md`; for
         * the site's root page, `/index.md`.
         */
        @JvmStatic
        fun markdownOf(page: URI): URI {
            val path = page.path.trimEnd('/').ifEmpty { "/index" }
            return URI(page.scheme, page.authority, "$path.md", null, null)
        }

        /**
         * The markdown source of the page at [page], under [source], as a static site generator such as
         * VitePress names it: `/guide/setup.html` and `/guide/setup` are `guide/setup.md`, a folder page
         * `/guide/` is `guide/index.md`, and the site's root page is `index.md`.
         */
        @JvmStatic
        fun sourceOf(page: URI, source: String): URI {
            val path = page.path.trimStart('/').removeSuffix(".html")
            val file = when {
                path.isEmpty() -> "index"
                path.endsWith("/") -> "${path}index"
                else -> path
            }
            return URI(source.trimEnd('/') + "/" + file + ".md")
        }
    }
}
