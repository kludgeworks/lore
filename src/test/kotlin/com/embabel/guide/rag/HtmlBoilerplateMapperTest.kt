/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URI

class HtmlBoilerplateMapperTest {

    private val mapper = HtmlBoilerplateMapper()
    private val uri = URI("https://docs.spring.io/spring-boot/reference/features/profiles.html")
    private val body = "Spring Profiles provide a way to segregate parts of your application configuration. ".repeat(5)

    private fun map(html: String) = String(mapper.map(html.toByteArray(), uri))

    @Test
    fun `keeps the Antora article and drops site furniture`() {
        val out = map(
            """<!DOCTYPE html><html><head><title>Profiles</title><script>var x = 1;</script></head><body>
               <header class="header"><nav class="navbar">Projects Learn Community</nav></header>
               <div class="nav-container"><nav class="nav">Spring Boot Overview Documentation</nav></div>
               <main class="article"><div class="toolbar">Search CTRL + k Edit this Page</div>
                 <article class="doc"><h1>Profiles</h1><p>$body</p><nav class="pagination">Previous Next</nav></article>
                 <aside class="toc">On this page</aside></main>
               <footer class="footer">Copyright Broadcom. All Rights Reserved.</footer></body></html>""",
        )
        assertTrue("<title>Profiles</title>" in out, "title kept for the parser")
        assertTrue("Spring Profiles provide a way" in out)
        listOf("var x", "Projects Learn", "Spring Boot Overview", "Search CTRL", "Previous Next", "On this page", "Broadcom")
            .forEach { assertFalse(it in out, "should drop '$it'") }
    }

    @Test
    fun `drops inline scripts from a page without a main element`() {
        val out = map("<html><body><div><p>$body</p></div><script>((storageKey2) => {})()</script></body></html>")
        assertTrue("Spring Profiles provide a way" in out)
        assertFalse("storageKey2" in out)
    }

    @Test
    fun `keeps the whole body when the main element is nearly empty`() {
        val out = map("<html><body><main>Loading</main><div><p>$body</p></div></body></html>")
        assertTrue("Spring Profiles provide a way" in out)
    }

    @Test
    fun `passes through content that is not an HTML page`() {
        val markdown = "# Title\n\n<script>kept</script> in markdown".toByteArray()
        assertArrayEquals(markdown, mapper.map(markdown, URI("file:///README.md")))
    }
}
