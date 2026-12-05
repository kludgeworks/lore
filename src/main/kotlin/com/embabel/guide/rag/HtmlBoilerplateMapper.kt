/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.agent.rag.ingestion.ContentMapper
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.ByteArrayInputStream
import java.net.URI
import java.nio.charset.StandardCharsets

/**
 * Strips page furniture from fetched HTML before Tika parses it, so it is never chunked or embedded.
 *
 * Without it, 1,636 of 1,649 Spring doc pages ended in chunks holding the Broadcom footer and site
 * navigation (2,645 chunks), and 708 of 988 Medium chunks held inline JavaScript (measured 2026-12-04).
 *
 * It removes scripts, styles, navigation, headers, footers, sidebars and tables of contents, then
 * keeps only the page's main content element when there is one: Antora's `article.doc`, else a
 * single `article` or `main`. Content that does not look like an HTML page passes through unchanged.
 */
class HtmlBoilerplateMapper : ContentMapper {

    override fun map(content: ByteArray, uri: URI): ByteArray {
        if (!looksLikeHtmlPage(content)) return content
        val doc = Jsoup.parse(ByteArrayInputStream(content), null, uri.toString())
        doc.select(FURNITURE).remove()

        val main = mainContent(doc.body())
        if (main != null && main.text().length >= MIN_MAIN_TEXT) {
            main.remove()
            doc.body().empty().appendChild(main)
        }

        doc.charset(StandardCharsets.UTF_8)
        doc.outputSettings().prettyPrint(false)
        return doc.outerHtml().toByteArray(StandardCharsets.UTF_8)
    }

    private fun mainContent(body: Element): Element? =
        body.selectFirst("article.doc")
            ?: body.select("article").singleOrNull()
            ?: body.select("main").singleOrNull()

    private fun looksLikeHtmlPage(content: ByteArray): Boolean {
        val head = String(content, 0, minOf(content.size, SNIFF_BYTES), StandardCharsets.ISO_8859_1)
            .trimStart('﻿', 'ï', '»', '¿', ' ', '\t', '\r', '\n')
            .lowercase()
        return head.startsWith("<!doctype html") || head.startsWith("<html") ||
            (head.startsWith("<!--") && "<html" in head)
    }

    private companion object {
        const val SNIFF_BYTES = 1024
        const val MIN_MAIN_TEXT = 200

        const val FURNITURE =
            "script, style, noscript, template, svg, iframe, form, button, " +
                "nav, header, footer, aside, " +
                "[role=navigation], [role=banner], [role=contentinfo], " +
                "#toc, .toc, #footer"
    }
}
