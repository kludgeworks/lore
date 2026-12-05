/*
 * Copyright 2026 The Project Contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.embabel.guide.rag

import com.embabel.agent.rag.store.ChunkingContentElementRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class FingerprintRefreshPolicyTest {

    private val url = "https://mise.jdx.dev/tasks/"
    private fun page(text: String) = SiteMarkdown.parse("# Tasks\n\n$text\n\n## File tasks {#file}\n\nScripts.\n", url)

    private fun store(stored: Boolean): ChunkingContentElementRepository =
        mock(ChunkingContentElementRepository::class.java).also {
            `when`(it.existsRootWithUri(url)).thenReturn(stored)
        }

    private val recorded = mutableMapOf<String, String>()
    private fun policy(refresh: Boolean, stored: String?) =
        FingerprintRefreshPolicy(refresh, { stored }, { uri, f -> recorded[uri] = f }, listOf("-SNAPSHOT"))

    @Test
    fun `a fingerprint changes with the text, not with a new parse of the same text`() {
        assertEquals(ContentFingerprint.of(page("Run them.")), ContentFingerprint.of(page("Run them.")))
        assertNotEquals(ContentFingerprint.of(page("Run them.")), ContentFingerprint.of(page("Run them all.")))
    }

    @Test
    fun `without refresh, a stored page is not read again, and a new one is`() {
        assertFalse(policy(refresh = false, stored = "x").shouldReread(store(stored = true), url))
        assertTrue(policy(refresh = false, stored = null).shouldReread(store(stored = false), url))
    }

    @Test
    fun `with refresh, a stored page is read again but written only when its text changed`() {
        val unchanged = ContentFingerprint.of(page("Run them."))
        val policy = policy(refresh = true, stored = unchanged)

        assertTrue(policy.shouldReread(store(stored = true), url))
        assertFalse(policy.shouldRefreshDocument(store(stored = true), page("Run them.")))
        assertTrue(policy.shouldRefreshDocument(store(stored = true), page("Run them all.")))
    }

    @Test
    fun `a stored page without a fingerprint gets one, and is not written again`() {
        val written = policy(refresh = true, stored = null).shouldRefreshDocument(store(stored = true), page("Run them."))

        assertFalse(written)
        assertEquals(ContentFingerprint.of(page("Run them.")), recorded[url])
    }

    @Test
    fun `a new page is written`() {
        assertTrue(policy(refresh = true, stored = null).shouldRefreshDocument(store(stored = false), page("Run them.")))
    }
}
